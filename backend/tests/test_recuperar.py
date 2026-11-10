"""Recuperar contraseña con un código enviado por email."""
from __future__ import annotations

from dataclasses import replace

import pytest
from fastapi.testclient import TestClient

from app import correo
from app.main import crear_app
from app import db as dbmod

from conftest import PASSWORD, crear_usuario

API = "/api/v1"


@pytest.fixture
def enviados(monkeypatch):
    lista = []
    monkeypatch.setattr(correo, "enviar_codigo", lambda ajustes, destino, nombre, codigo, minutos: lista.append((destino, codigo)))
    return lista


@pytest.fixture
def client_correo(cfg):
    aplicacion = crear_app(replace(cfg, smtp_host="smtp.test", smtp_usuario="jcp@test.com"))
    with TestClient(aplicacion) as c:
        yield c
    dbmod.engine.dispose()


def login(c, email, password, cliente="app"):
    cuerpo = {"email": email, "password": password, "cliente": cliente}
    if cliente == "app":
        cuerpo["dispositivo_id"] = "disp-recuperar-1"
    return c.post(f"{API}/auth/login", json=cuerpo)


def test_sin_smtp_responde_no_disponible(client):
    r = client.post(f"{API}/auth/recuperar", json={"email": "a@b.com"})
    assert r.status_code == 503 and r.json()["error"]["codigo"] == "RECUPERACION_NO_DISPONIBLE"


def test_flujo_completo_cambia_password_y_cierra_sesiones(client_correo, enviados):
    u = crear_usuario("turista", email="olvido@test.com")
    token = login(client_correo, u.email, PASSWORD).json()["token"]

    r = client_correo.post(f"{API}/auth/recuperar", json={"email": "OLVIDO@test.com "})
    assert r.status_code == 200 and r.json()["ok"] is True
    assert len(enviados) == 1 and enviados[0][0] == "olvido@test.com"
    codigo = enviados[0][1]
    assert len(codigo) == 6 and codigo.isdigit()

    r = client_correo.post(f"{API}/auth/recuperar/confirmar", json={"email": u.email, "codigo": codigo, "nueva": "nueva-clave-99"})
    assert r.status_code == 200, r.text
    # La sesión vieja quedó revocada y la contraseña vieja ya no sirve
    assert client_correo.get(f"{API}/auth/yo", headers={"Authorization": f"Bearer {token}"}).status_code == 401
    assert login(client_correo, u.email, PASSWORD).status_code == 401
    assert login(client_correo, u.email, "nueva-clave-99").status_code == 200
    # El código es de un solo uso
    r = client_correo.post(f"{API}/auth/recuperar/confirmar", json={"email": u.email, "codigo": codigo, "nueva": "otra-clave-99"})
    assert r.status_code == 400 and r.json()["error"]["codigo"] == "CODIGO_INVALIDO"


def test_email_inexistente_responde_igual_y_no_envia(client_correo, enviados):
    r = client_correo.post(f"{API}/auth/recuperar", json={"email": "nadie@test.com"})
    assert r.status_code == 200 and r.json()["ok"] is True
    assert enviados == []


def test_codigo_incorrecto_descuenta_intentos_y_se_invalida(client_correo, enviados):
    u = crear_usuario("residente", email="res-olvido@test.com")
    client_correo.post(f"{API}/auth/recuperar", json={"email": u.email})
    codigo = enviados[-1][1]
    malo = "000000" if codigo != "000000" else "111111"
    for esperado in (4, 3, 2, 1, 0):
        r = client_correo.post(f"{API}/auth/recuperar/confirmar", json={"email": u.email, "codigo": malo, "nueva": "nueva-clave-99"})
        assert r.status_code == 400 and r.json()["error"]["datos"]["intentos_restantes"] == esperado
    # Tras 5 fallos el código correcto tampoco sirve: hay que pedir otro
    r = client_correo.post(f"{API}/auth/recuperar/confirmar", json={"email": u.email, "codigo": codigo, "nueva": "nueva-clave-99"})
    assert r.status_code == 400


def test_pedir_otro_codigo_invalida_el_anterior(client_correo, enviados):
    u = crear_usuario("turista", email="dos-codigos@test.com")
    client_correo.post(f"{API}/auth/recuperar", json={"email": u.email})
    client_correo.post(f"{API}/auth/recuperar", json={"email": u.email})
    viejo, nuevo = enviados[0][1], enviados[1][1]
    if viejo != nuevo:
        r = client_correo.post(f"{API}/auth/recuperar/confirmar", json={"email": u.email, "codigo": viejo, "nueva": "nueva-clave-99"})
        assert r.status_code == 400
    r = client_correo.post(f"{API}/auth/recuperar/confirmar", json={"email": u.email, "codigo": nuevo, "nueva": "nueva-clave-99"})
    assert r.status_code == 200


def test_limite_de_pedidos_por_email(client_correo, enviados):
    u = crear_usuario("turista", email="spam@test.com")
    for _ in range(3):
        assert client_correo.post(f"{API}/auth/recuperar", json={"email": u.email}).status_code == 200
    r = client_correo.post(f"{API}/auth/recuperar", json={"email": u.email})
    assert r.status_code == 429 and r.json()["error"]["codigo"] == "DEMASIADOS_INTENTOS"
    assert len(enviados) == 3


def test_cuenta_bloqueada_no_recibe_codigo(client_correo, enviados):
    crear_usuario("turista", email="bloq@test.com", bloqueado=True)
    assert client_correo.post(f"{API}/auth/recuperar", json={"email": "bloq@test.com"}).status_code == 200
    assert enviados == []


def test_validaciones_de_formato(client_correo):
    r = client_correo.post(f"{API}/auth/recuperar/confirmar", json={"email": "a@b.com", "codigo": "12ab56", "nueva": "nueva-clave-99"})
    assert r.status_code == 422
    r = client_correo.post(f"{API}/auth/recuperar/confirmar", json={"email": "a@b.com", "codigo": "123456", "nueva": "corta"})
    assert r.status_code == 422
