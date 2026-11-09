// Tutorial de instalación de la APK: se abre al tocar cualquier enlace a la APK (portada y panel).
// La app todavía no está en Play Store, así que Android muestra avisos que asustan: los explicamos por marca.
import { h, abrirModal, segmentado, icono } from './ui.js';

const URL_APK = '/descargas/jujuy-pass.apk';

const DESCARGAR = 'Tocá “Descargar la app”. Si el navegador avisa que el archivo puede ser peligroso, tocá “Descargar de todas formas” (es la app oficial de este sitio).';
const PLAY_PROTECT = 'Si aparece Google Play Protect (“App no verificada” o “Bloqueada por Play Protect”), tocá “Más detalles” y después “Instalar de todas formas”.';
const FINAL = 'Abrí Jujuy Pass, creá tu cuenta o ingresá, y cuando te lo pida permití el acceso a la ubicación (se usa solo para confirmar que estás en cada lugar).';

const MARCAS = {
  samsung: {
    nombre: 'Samsung',
    pasos: [
      DESCARGAR,
      'Abrí la descarga desde la notificación, o entrá a la app “Mis archivos” → “Descargas” → jujuy-pass.apk.',
      'Si dice que tu teléfono no permite instalar apps de esta fuente, tocá “Ajustes”, activá “Permitir de esta fuente” y volvé atrás.',
      'Tocá “Instalar”. ' + PLAY_PROTECT,
      'Si no te deja instalar y nombra el “Bloqueador automático” (Auto Blocker), desactivalo en Ajustes → Seguridad y privacidad → Bloqueador automático, instalá la app y después lo podés volver a activar.',
      FINAL,
    ],
  },
  xiaomi: {
    nombre: 'Xiaomi / Redmi / POCO',
    pasos: [
      DESCARGAR,
      'Abrí la descarga desde la notificación, o entrá a la app “Archivos” (Gestor de archivos) → “Descargas”.',
      'Si te pide permiso para instalar apps desconocidas, activá “Permitir de esta fuente” para el navegador (Chrome) y volvé atrás.',
      'Xiaomi puede mostrar una advertencia de seguridad con una cuenta regresiva: esperá, marcá “Soy consciente de los riesgos” y tocá “Instalar de todos modos” o “Continuar”. Si te pide la cuenta Xiaomi, es solo para confirmar.',
      PLAY_PROTECT,
      FINAL,
    ],
  },
  motorola: {
    nombre: 'Motorola',
    pasos: [
      DESCARGAR,
      'Abrí la descarga desde la notificación, o entrá a la app “Files” (Archivos de Google) → “Descargas”.',
      'Si dice que no se permite instalar apps de esta fuente, tocá “Configuración”, activá “Permitir de esta fuente” y volvé atrás.',
      'Tocá “Instalar”. ' + PLAY_PROTECT,
      FINAL,
    ],
  },
  huawei: {
    nombre: 'Huawei / Honor',
    pasos: [
      DESCARGAR,
      'Abrí la descarga desde la notificación, o entrá a la app “Archivos” → “Descargas”.',
      'Si aparece “Instalación bloqueada” o “apps de fuentes externas”, tocá “Ajustes” y permití instalar desde el navegador. En algunos modelos está en Ajustes → Seguridad → Más ajustes → Instalar apps de fuentes externas.',
      'Si aparece una advertencia de seguridad, tocá “Instalar de todas formas”.',
      FINAL,
    ],
  },
  otro: {
    nombre: 'Otro Android',
    pasos: [
      DESCARGAR,
      'Abrí la descarga desde la notificación, o desde la app de archivos del teléfono → “Descargas”.',
      'Si dice que no se permite instalar apps de esta fuente, tocá “Ajustes” / “Configuración”, activá “Permitir de esta fuente” y volvé atrás.',
      'Tocá “Instalar”. ' + PLAY_PROTECT,
      FINAL,
    ],
  },
};

const esAndroid = () => /Android/i.test(navigator.userAgent);
const esIOS = () => /iPhone|iPad|iPod/i.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);

/** Intenta adivinar la marca. Chrome recorta el modelo del User-Agent, pero lo da por userAgentData. */
async function detectarMarca() {
  let texto = navigator.userAgent;
  try {
    const d = await navigator.userAgentData?.getHighEntropyValues?.(['model']);
    if (d?.model) texto += ' ' + d.model;
  } catch { /* sin datos */ }
  if (/SAMSUNG|SM-[A-Z0-9]/i.test(texto)) return 'samsung';
  if (/Xiaomi|Redmi|POCO|MIUI|HyperOS|\b2\d{3}[0-9A-Z]{5,7}\b|\bM2\d{3}/i.test(texto)) return 'xiaomi';
  if (/moto|motorola|XT\d{4}/i.test(texto)) return 'motorola';
  if (/HUAWEI|HONOR|HarmonyOS/i.test(texto)) return 'huawei';
  return 'otro';
}

export async function abrirTutorialApk(url = URL_APK) {
  const marcaInicial = esAndroid() ? await detectarMarca() : 'otro';
  const lista = h('ol', { class: 'pasos-instalacion' });
  const pintar = (marca) => {
    lista.replaceChildren(...MARCAS[marca].pasos.map((p) => h('li', {}, p)));
  };
  pintar(marcaInicial);

  const aviso = esIOS()
    ? h('div', { class: 'aviso' }, icono('info'), h('div', {}, 'La app es solo para Android. Desde iPhone podés usar la web: tocá “Ingresar” en la página principal.'))
    : !esAndroid()
      ? h('div', { class: 'aviso aviso-info' }, icono('info'), h('div', {}, 'Estás en una computadora. Abrí esta página desde tu celular Android para descargar e instalar la app directamente.'))
      : null;

  const bDescargar = h('a', { class: 'btn btn-primario btn-grande', href: url, download: '' }, icono('descarga'), h('span', {}, 'Descargar la app'));
  const m = abrirModal({
    titulo: 'Cómo instalar Jujuy Pass',
    ancho: true,
    contenido: [
      aviso,
      h('p', { class: 'texto-2' }, 'La app todavía no está en Play Store, por eso Android muestra algunos avisos al instalarla. Es normal: seguí estos pasos según la marca de tu celular.'),
      h('p', { class: 'sin-margen', style: { fontWeight: '650' } }, '¿Qué celular tenés?'),
      h('div', { class: 'mt-1', style: { overflowX: 'auto' } }, segmentado({
        etiqueta: 'Marca del celular',
        valor: marcaInicial,
        opciones: Object.entries(MARCAS).map(([valor, x]) => ({ valor, texto: x.nombre })),
        alCambiar: pintar,
      })),
      lista,
      h('p', { class: 'texto-chico texto-2 sin-margen' }, 'Descargala solo desde este sitio. Si tenés dudas, escribinos.'),
    ],
    pie: [h('button', { type: 'button', class: 'btn', on: { click: () => m.cerrar() } }, 'Cerrar'), bDescargar],
  });
  bDescargar.focus();
}

// Cualquier enlace a la APK abre el tutorial (el botón de adentro descarga de verdad).
document.addEventListener('click', (e) => {
  const a = e.target.closest?.('a[href$=".apk"]');
  if (!a || a.closest('dialog')) return;
  if (e.ctrlKey || e.metaKey || e.shiftKey || e.button !== 0) return;
  e.preventDefault();
  abrirTutorialApk(a.getAttribute('href'));
});
