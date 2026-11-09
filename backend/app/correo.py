"""Envío de emails por SMTP (biblioteca estándar). Se usa para el código de recuperación de contraseña.

Configuración (variables JCP_SMTP_*): con Gmail, host smtp.gmail.com, puerto 587 y una "contraseña de
aplicación" de 16 letras (no la contraseña normal de la cuenta). Puerto 465 usa SSL directo; otro, STARTTLS.
"""
from __future__ import annotations

import html
import logging
import smtplib
import ssl
from email.message import EmailMessage
from email.utils import formataddr

from .config import Config

log = logging.getLogger("jcp.correo")


def _mensaje(cfg: Config, destino: str, nombre: str, codigo: str) -> EmailMessage:
    m = EmailMessage()
    remitente = cfg.smtp_remitente or cfg.smtp_usuario
    m["From"] = formataddr(("Jujuy Ciudad Pass", remitente))
    m["To"] = destino
    m["Subject"] = f"{codigo} es tu código para cambiar la contraseña"
    minutos = cfg.recuperacion_duracion_min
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


def enviar_codigo(cfg: Config, destino: str, nombre: str, codigo: str) -> None:
    """Envía el código. Se llama en segundo plano: los errores se registran, no se propagan al usuario."""
    try:
        m = _mensaje(cfg, destino, nombre, codigo)
        contexto = ssl.create_default_context()
        if cfg.smtp_puerto == 465:
            servidor = smtplib.SMTP_SSL(cfg.smtp_host, cfg.smtp_puerto, timeout=20, context=contexto)
        else:
            servidor = smtplib.SMTP(cfg.smtp_host, cfg.smtp_puerto, timeout=20)
            servidor.starttls(context=contexto)
        with servidor:
            if cfg.smtp_usuario:
                servidor.login(cfg.smtp_usuario, cfg.smtp_password)
            servidor.send_message(m)
        log.info("Código de recuperación enviado a %s", destino)
    except Exception:  # noqa: BLE001 - cualquier falla de red/SMTP se registra
        log.exception("No se pudo enviar el código de recuperación a %s", destino)
