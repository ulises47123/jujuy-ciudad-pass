"""Envío de emails por SMTP (biblioteca estándar). Se usa para el código de recuperación de contraseña.

De dónde sale la cuenta de correo:
1. La que guarda el admin desde el panel web (tabla `configuracion_correo`). Si existe, manda ella: si el admin
   la desactiva, no se envían emails aunque haya variables de entorno.
2. Si no hay nada guardado en el panel, las variables JCP_SMTP_* del servidor.

Con Gmail: host smtp.gmail.com, puerto 465 y una "contraseña de aplicación" de 16 letras (no la contraseña normal
de la cuenta). Puerto 465 usa SSL directo; cualquier otro (587), STARTTLS. Desde el servidor de producción salen
los dos.
"""
from __future__ import annotations

import html
import logging
import smtplib
import socket
import ssl
from dataclasses import dataclass
from email.message import EmailMessage
from email.utils import formataddr

from sqlalchemy.orm import Session

from .config import obtener_config
from .modelos import ConfiguracionCorreo

log = logging.getLogger("jcp.correo")

NOMBRE_REMITENTE = "Jujuy Ciudad Pass"


@dataclass(frozen=True)
class AjustesSmtp:
    host: str
    puerto: int
    usuario: str
    password: str
    remitente: str
    origen: str  # "panel" o "servidor"

    @property
    def direccion_remitente(self) -> str:
        return self.remitente or self.usuario


class ErrorCorreo(Exception):
    """Falla al enviar, con un mensaje en castellano que se le puede mostrar al admin."""

    def __init__(self, mensaje: str, etapa: str = ""):
        super().__init__(mensaje)
        self.etapa = etapa


def ajustes_vigentes(db: Session) -> AjustesSmtp | None:
    fila = db.get(ConfiguracionCorreo, 1)
    if fila is not None:
        if not (fila.activo and fila.host):
            return None
        return AjustesSmtp(fila.host, fila.puerto, fila.usuario, fila.password, fila.remitente or "", "panel")
    cfg = obtener_config()
    if not cfg.smtp_host:
        return None
    return AjustesSmtp(cfg.smtp_host, cfg.smtp_puerto, cfg.smtp_usuario, cfg.smtp_password, cfg.smtp_remitente,
                       "servidor")


MENSAJE_LOGIN = ("El servidor de correo rechazó el usuario o la contraseña. Con Gmail tenés que usar una "
                 "contraseña de aplicación de 16 letras (no la contraseña normal) y tener activada la "
                 "verificación en 2 pasos.")


def _traducir(e: Exception, etapa: str = "", puerto: int = 0) -> str:
    # Gmail a veces corta la conexión (en vez de responder 535) cuando el usuario o la clave no sirven.
    if isinstance(e, smtplib.SMTPAuthenticationError) or (
            etapa == "login" and isinstance(e, smtplib.SMTPServerDisconnected)):
        return MENSAJE_LOGIN
    if isinstance(e, smtplib.SMTPSenderRefused):
        return "El servidor de correo no acepta ese remitente. Usá la misma dirección de la cuenta."
    if isinstance(e, smtplib.SMTPRecipientsRefused):
        return "El servidor de correo rechazó la dirección de destino."
    if isinstance(e, socket.gaierror):
        return "No se encontró el servidor de correo. Revisá el campo Servidor (para Gmail: smtp.gmail.com)."
    if etapa == "conectar" and puerto != 465 and isinstance(e, (TimeoutError, socket.timeout, smtplib.SMTPServerDisconnected)):
        return (f"El servidor de correo no respondió por el puerto {puerto}. Probá con el 465 (SSL), que en Gmail "
                "funciona igual.")
    if isinstance(e, (TimeoutError, socket.timeout)):
        return "El servidor de correo no respondió a tiempo. Revisá el servidor y el puerto (Gmail: 465)."
    if isinstance(e, ssl.SSLError):
        return "Falló la conexión segura. Con el puerto 587 se usa STARTTLS; con el 465, SSL."
    if isinstance(e, smtplib.SMTPResponseException):
        return f"El servidor de correo respondió con un error ({e.smtp_code})."
    if isinstance(e, (ConnectionError, OSError, smtplib.SMTPConnectError, smtplib.SMTPServerDisconnected)):
        return "No se pudo conectar con el servidor de correo. Revisá el servidor y el puerto (Gmail: 465)."
    return "No se pudo enviar el email."


def enviar(ajustes: AjustesSmtp, mensaje: EmailMessage) -> None:
    """Envía el mensaje. Si falla, lanza ErrorCorreo con una explicación entendible."""
    etapa = "conectar"
    try:
        contexto = ssl.create_default_context()
        if ajustes.puerto == 465:
            servidor = smtplib.SMTP_SSL(ajustes.host, ajustes.puerto, timeout=20, context=contexto)
        else:
            servidor = smtplib.SMTP(ajustes.host, ajustes.puerto, timeout=20)
            servidor.starttls(context=contexto)
        with servidor:
            if ajustes.usuario:
                etapa = "login"
                servidor.login(ajustes.usuario, ajustes.password)
            etapa = "enviar"
            servidor.send_message(mensaje)
    except Exception as e:  # noqa: BLE001 - cualquier falla de red/SMTP se traduce
        raise ErrorCorreo(_traducir(e, etapa, ajustes.puerto), etapa) from e


def _base(ajustes: AjustesSmtp, destino: str, asunto: str) -> EmailMessage:
    m = EmailMessage()
    m["From"] = formataddr((NOMBRE_REMITENTE, ajustes.direccion_remitente))
    m["To"] = destino
    m["Subject"] = asunto
    return m


def mensaje_codigo(ajustes: AjustesSmtp, destino: str, nombre: str, codigo: str, minutos: int) -> EmailMessage:
    m = _base(ajustes, destino, f"{codigo} es tu código para cambiar la contraseña")
    m.set_content(
        f"Hola {nombre}:\n\n"
        f"Tu código para elegir una contraseña nueva en Jujuy Ciudad Pass es:\n\n"
        f"    {codigo}\n\n"
        f"Vence en {minutos} minutos. Si no lo pediste vos, ignorá este mensaje: tu contraseña no cambia.\n\n"
        f"Jujuy Ciudad Pass"
    )
    m.add_alternative(
        f"""<div style="font-family:Arial,sans-serif;max-width:480px;color:#292524">
<p>Hola {html.escape(nombre)}:</p>
<p>Tu código para elegir una contraseña nueva en <strong>Jujuy Ciudad Pass</strong> es:</p>
<p style="font-size:32px;font-weight:bold;letter-spacing:6px;color:#c25e2e">{codigo}</p>
<p>Vence en {minutos} minutos. Si no lo pediste vos, ignorá este mensaje: tu contraseña no cambia.</p>
</div>""",
        subtype="html",
    )
    return m


def mensaje_prueba(ajustes: AjustesSmtp, destino: str) -> EmailMessage:
    m = _base(ajustes, destino, "Prueba de correo de Jujuy Ciudad Pass")
    m.set_content(
        "¡Funciona!\n\n"
        "Este es un email de prueba enviado desde el panel de administración de Jujuy Ciudad Pass.\n"
        "Desde ahora, quienes se olviden la contraseña van a recibir su código desde esta cuenta.\n"
    )
    return m


def enviar_codigo(ajustes: AjustesSmtp, destino: str, nombre: str, codigo: str, minutos: int) -> None:
    """Envía el código de recuperación. Corre en segundo plano: los errores se registran, no llegan al usuario."""
    try:
        enviar(ajustes, mensaje_codigo(ajustes, destino, nombre, codigo, minutos))
        log.info("Código de recuperación enviado a %s", destino)
    except ErrorCorreo as e:
        log.error("No se pudo enviar el código de recuperación a %s: %s", destino, e, exc_info=e.__cause__)
