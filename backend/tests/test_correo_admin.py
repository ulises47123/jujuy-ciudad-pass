"""Cuenta de correo cargada por el admin desde el panel."""
from __future__ import annotations

import smtplib

import pytest

from app import correo
from app import db as dbmod
from conftest import cliente_web, crear_usuario, login_app

API = "/api/v1"
CUENTA = {"host": "smtp.gmail.com", "puerto": 465, "usuario": "Jujuypass@Gmail.com",
          "password": "abcd efgh ijkl mnop", "activo": True}


@pytest.fixture
def admin(app):
    u = crear_usuario("admin", email="admin-correo@test.com")
    return cliente_web(app, u.email)


@pytest.fixture
def enviados(monkeypatch):
    lista = []
    monkeypatch.setattr(correo, "enviar", lambda ajustes, mensaje: lista.append((ajustes, mensaje)))
    return lista


def test_solo_admin_puede_ver_y_cambiar(app, client):
    for rol in ("turista", "residente"):
        h = login_app(client, crear_usuario(rol).email)
        assert client.get(f"{API}/admin/correo", headers=h).status_code == 403
        assert client.put(f"{API}/admin/correo", json=CUENTA, headers=h).status_code == 403
    neg = cliente_web(app, crear_usuario("negocio").email)
    assert neg.get(f"{API}/admin/correo").status_code == 403
    assert neg.post(f"{API}/admin/correo/probar", json={}).status_code == 403
    assert client.get(f"{API}/admin/correo").status_code == 401


def test_guardar_no_devuelve_la_password_y_habilita_recuperar(admin, client, monkeypatch):
    codigos = []
    monkeypatch.setattr(correo, "enviar_codigo", lambda *a: codigos.append(a))
    r = admin.get(f"{API}/admin/correo")
    assert r.status_code == 200 and r.json()["habilitado"] is False
    assert client.post(f"{API}/auth/recuperar", json={"email": "x@y.com"}).status_code == 503

    r = admin.put(f"{API}/admin/correo", json=CUENTA)
    assert r.status_code == 200, r.text
    d = r.json()
    assert d["habilitado"] is True and d["origen"] == "panel" and d["password_guardada"] is True
    assert d["usuario"] == "jujuypass@gmail.com"
    assert "password" not in d and "abcd" not in r.text

    u = crear_usuario("turista", email="olvido@test.com")
    assert client.post(f"{API}/auth/recuperar", json={"email": u.email}).status_code == 200
    ajustes = codigos[0][0]
    assert ajustes.password == "abcdefghijklmnop"  # sin los espacios que muestra Gmail
    assert ajustes.usuario == "jujuypass@gmail.com"


def test_password_vacia_conserva_la_guardada(admin):
    assert admin.put(f"{API}/admin/correo", json={**CUENTA, "password": None}).status_code == 422  # primera vez
    admin.put(f"{API}/admin/correo", json=CUENTA)
    r = admin.put(f"{API}/admin/correo", json={**CUENTA, "password": "", "puerto": 2525})
    assert r.status_code == 200 and r.json()["puerto"] == 2525 and r.json()["password_guardada"] is True
    with dbmod.SessionLocal() as s:
        assert correo.ajustes_vigentes(s).password == "abcdefghijklmnop"


def test_desactivar_y_borrar(admin, client):
    admin.put(f"{API}/admin/correo", json={**CUENTA, "activo": False})
    assert admin.get(f"{API}/admin/correo").json()["habilitado"] is False
    assert client.post(f"{API}/auth/recuperar", json={"email": "x@y.com"}).status_code == 503
    assert admin.post(f"{API}/admin/correo/probar", json={}).status_code == 409
    r = admin.delete(f"{API}/admin/correo")
    assert r.status_code == 200 and r.json()["usuario"] == ""


def test_validaciones(admin):
    assert admin.put(f"{API}/admin/correo", json={**CUENTA, "usuario": "no-es-email"}).status_code == 422
    assert admin.put(f"{API}/admin/correo", json={**CUENTA, "host": "smtp gmail"}).status_code == 422
    assert admin.put(f"{API}/admin/correo", json={**CUENTA, "puerto": 0}).status_code == 422


def test_probar_envia_al_admin_o_al_destino(admin, enviados):
    admin.put(f"{API}/admin/correo", json=CUENTA)
    r = admin.post(f"{API}/admin/correo/probar", json={})
    assert r.status_code == 200 and r.json()["destino"] == "admin-correo@test.com"
    r = admin.post(f"{API}/admin/correo/probar", json={"destino": "otro@test.com"})
    assert r.status_code == 200
    ajustes, mensaje = enviados[-1]
    assert mensaje["To"] == "otro@test.com" and "jujuypass@gmail.com" in mensaje["From"]


def test_probar_explica_el_error(admin, monkeypatch):
    admin.put(f"{API}/admin/correo", json=CUENTA)

    def fallar(ajustes, mensaje):
        try:
            raise smtplib.SMTPAuthenticationError(535, b"Username and Password not accepted")
        except smtplib.SMTPException as e:
            raise correo.ErrorCorreo(correo._traducir(e)) from e

    monkeypatch.setattr(correo, "enviar", fallar)
    r = admin.post(f"{API}/admin/correo/probar", json={})
    assert r.status_code == 502
    assert r.json()["error"]["codigo"] == "CORREO_FALLO"
    assert "contraseña de aplicación" in r.json()["error"]["mensaje"]


def test_mensajes_de_error_segun_la_etapa():
    cortado = smtplib.SMTPServerDisconnected("Connection unexpectedly closed")
    assert "contraseña de aplicación" in correo._traducir(cortado, "login", 465)
    assert "465" in correo._traducir(TimeoutError(), "conectar", 587)
    assert "465" in correo._traducir(cortado, "conectar", 587)
    assert "no respondió a tiempo" in correo._traducir(TimeoutError(), "enviar", 465)
