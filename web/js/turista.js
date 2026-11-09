// Panel web del turista (opcional): consultar puntos, lugares, cupones e historial, y canjear beneficios.
// Las visitas (GPS + trivia) se hacen solo desde la app Android: el servidor exige el dispositivo y muestras GPS.
import { get, post } from './api.js';
import {
  h, boton, vaciar, toast, toastError, cargarEn, estadoVacio, tituloSeccion, confirmar, conCarga,
  fecha, numero, badgeEstado, badge, icono, copiar,
} from './ui.js';

const URL_APK = '/descargas/jujuy-pass.apk';
const RANGOS = [
  { nombre: 'Novato', desde: 0 },
  { nombre: 'Explorador', desde: 150 },
  { nombre: 'Maestro Andino', desde: 300 },
];

export const secciones = [
  { id: 'inicio', titulo: 'Mi cuenta', icono: 'estrella', render: renderInicio },
  { id: 'lugares', titulo: 'Lugares', icono: 'pin', render: renderLugares },
  { id: 'beneficios', titulo: 'Beneficios', icono: 'regalo', render: renderBeneficios },
  { id: 'cupones', titulo: 'Mis cupones', icono: 'ticket', render: renderCupones },
  { id: 'visitas', titulo: 'Mis visitas', icono: 'calendario', render: renderVisitas },
  { id: 'recomendaciones', titulo: 'Recomendaciones', icono: 'mensaje', render: renderRecomendaciones },
];

const lista = (r) => (Array.isArray(r) ? r : (r?.items || []));

function rangoInfo(puntos) {
  let actual = RANGOS[0];
  let siguiente = null;
  for (let i = 0; i < RANGOS.length; i++) {
    if (puntos >= RANGOS[i].desde) { actual = RANGOS[i]; siguiente = RANGOS[i + 1] || null; }
  }
  return { actual, siguiente };
}

function avisoApp(texto) {
  return h('div', { class: 'aviso aviso-info' }, icono('android'),
    h('div', {}, h('p', { class: 'sin-margen' }, texto),
      h('a', { class: 'btn btn-turquesa btn-chico mt-1', href: URL_APK, download: '' }, icono('descarga'), h('span', {}, 'Descargar la app (Android)'))));
}

/* ================================================================ Mi cuenta */

function renderInicio(main, ctx) {
  const zona = h('div', {});
  main.append(tituloSeccion(`¡Hola, ${ctx.usuario()?.nombre || 'turista'}!`, 'Tus puntos y tu progreso en Jujuy Ciudad Pass.'), zona);

  cargarEn(zona, () => ctx.refrescarUsuario().catch(() => ctx.usuario()), (u) => {
    const puntos = Number(u.puntos || 0);
    const historicos = Number(u.puntos_historicos || 0);
    const { actual, siguiente } = rangoInfo(historicos);
    const porcentaje = siguiente ? Math.min(100, Math.round(((historicos - actual.desde) / (siguiente.desde - actual.desde)) * 100)) : 100;

    zona.append(
      h('section', { class: 'tarjeta', 'aria-labelledby': 'mis-puntos' },
        h('h2', { id: 'mis-puntos' }, 'Tus puntos'),
        h('div', { class: 'grilla-stats' },
          h('div', { class: 'stat stat-terracota' }, h('span', { class: 'stat-valor' }, numero(puntos)), h('span', { class: 'stat-etiqueta' }, 'Para canjear')),
          h('div', { class: 'stat stat-turquesa' }, h('span', { class: 'stat-valor' }, numero(historicos)), h('span', { class: 'stat-etiqueta' }, 'Ganados en total')),
          h('div', { class: 'stat stat-sol' }, h('span', { class: 'stat-valor', style: { fontSize: '1.2rem' } }, u.rango || actual.nombre), h('span', { class: 'stat-etiqueta' }, 'Rango'))),
        h('div', { class: 'mt-2' },
          h('div', { class: 'fila entre texto-chico' },
            h('span', {}, siguiente ? `Próximo rango: ${siguiente.nombre}` : '¡Llegaste al rango máximo!'),
            siguiente ? h('span', { class: 'texto-2' }, `Te faltan ${numero(siguiente.desde - historicos)} puntos`) : null),
          h('div', { class: 'progreso mt-1', role: 'progressbar', 'aria-valuemin': '0', 'aria-valuemax': '100', 'aria-valuenow': String(porcentaje), 'aria-label': 'Progreso hacia el próximo rango' },
            h('div', { style: { width: porcentaje + '%' } })))),
      h('div', { class: 'mt-2' }, avisoApp('Para sumar puntos visitá los lugares con la app: al llegar tocás “Estoy aquí”, la app verifica tu ubicación y te hace una pregunta. Desde la web podés ver tus puntos, canjear beneficios y consultar tus cupones.')),
      h('div', { class: 'fila mt-2', style: { flexWrap: 'wrap', gap: '.5rem' } },
        boton('Ver beneficios', { clase: 'btn-primario', icono: 'regalo', on: () => ctx.ir('beneficios') }),
        boton('Mis cupones', { icono: 'ticket', on: () => ctx.ir('cupones') }),
        boton('Lugares para visitar', { icono: 'pin', on: () => ctx.ir('lugares') })));
  }, 'Cargando tu cuenta…');
}

/* ================================================================ Lugares */

function renderLugares(main) {
  const zona = h('div', {});
  main.append(tituloSeccion('Lugares para visitar', 'Cada lugar suma puntos cuando lo visitás con la app y respondés la pregunta.'), zona);

  cargarEn(zona, () => get('/lugares'), (r) => {
    const lugares = lista(r).slice().sort((a, b) => Number(a.visitado) - Number(b.visitado) || a.nombre.localeCompare(b.nombre));
    if (!lugares.length) { estadoVacio(zona, 'Todavía no hay lugares para visitar. ¡Volvé pronto!', { ic: 'pin' }); return; }
    const visitados = lugares.filter((l) => l.visitado).length;
    zona.append(
      h('p', { class: 'texto-2' }, `Visitaste ${numero(visitados)} de ${numero(lugares.length)} lugares.`),
      h('div', { class: 'grilla' }, lugares.map((l) => h('article', { class: 'item' },
        h('div', { class: 'fila entre' }, h('h3', { class: 'crecer' }, l.nombre),
          l.visitado ? badge('Visitado', 'badge-ok') : badge(`${numero(l.puntos)} puntos`, 'badge-pendiente')),
        h('div', { class: 'meta' }, l.categoria ? badge(l.categoria, 'badge-info') : null, l.direccion ? h('span', {}, l.direccion) : null),
        l.descripcion ? h('p', { class: 'descripcion' }, l.descripcion) : null,
        h('a', {
          href: `https://www.openstreetmap.org/?mlat=${l.latitud}&mlon=${l.longitud}#map=17/${l.latitud}/${l.longitud}`,
          target: '_blank', rel: 'noopener', class: 'texto-chico',
        }, icono('pin'), ' Ver en el mapa')))));
  }, 'Cargando lugares…');
}

/* ================================================================ Beneficios */

function renderBeneficios(main, ctx) {
  const saldo = h('div', {});
  const zona = h('div', {});
  main.append(tituloSeccion('Beneficios', 'Canjeá tus puntos por descuentos y regalos en negocios adheridos.'), saldo, zona);

  const pintarSaldo = (u) => vaciar(saldo).append(h('div', { class: 'aviso mb-2', role: 'status' }, icono('monedas'),
    h('div', {}, 'Tenés ', h('strong', {}, `${numero(u?.puntos ?? 0)} puntos`), ' para canjear.')));

  const cargar = () => cargarEn(zona, async () => {
    const [beneficios, u] = await Promise.all([get('/beneficios'), ctx.refrescarUsuario().catch(() => ctx.usuario())]);
    return { beneficios: lista(beneficios), u };
  }, ({ beneficios, u }) => {
    pintarSaldo(u);
    if (!beneficios.length) { estadoVacio(zona, 'Todavía no hay beneficios disponibles. Pronto se van a sumar negocios.', { ic: 'regalo' }); return; }
    const puntos = Number(u?.puntos || 0);
    zona.append(h('div', { class: 'grilla' }, beneficios.map((b) => {
      const alcanza = puntos >= b.puntos;
      const bCanjear = boton(alcanza ? 'Canjear' : `Te faltan ${numero(b.puntos - puntos)} puntos`, {
        clase: alcanza ? 'btn-primario btn-chico' : 'btn-chico', icono: alcanza ? 'regalo' : undefined,
      });
      if (!alcanza) bCanjear.disabled = true;
      bCanjear.addEventListener('click', () => canjear(b, bCanjear));
      return h('article', { class: 'item' },
        h('div', { class: 'fila entre' }, h('h3', { class: 'crecer' }, b.titulo), badge(`${numero(b.puntos)} puntos`, 'badge-pendiente')),
        h('div', { class: 'meta' }, h('strong', {}, b.negocio?.nombre || ''), b.negocio?.direccion ? h('span', {}, b.negocio.direccion) : null),
        b.descripcion ? h('p', { class: 'descripcion' }, b.descripcion) : null,
        h('p', { class: 'texto-chico texto-2' }, `Válido ${numero(b.dias_validez)} días desde el canje`,
          b.stock_restante !== null && b.stock_restante !== undefined ? ` · Quedan ${numero(b.stock_restante)}` : ''),
        bCanjear);
    })));
  }, 'Cargando beneficios…');

  async function canjear(b, btn) {
    const ok = await confirmar({
      titulo: 'Confirmar canje',
      mensaje: `¿Canjear “${b.titulo}” por ${numero(b.puntos)} puntos?`,
      detalle: `En ${b.negocio?.nombre || 'el negocio'}. El cupón vale ${numero(b.dias_validez)} días.`,
      textoConfirmar: 'Canjear',
    });
    if (!ok) return;
    await conCarga(btn, async () => {
      try {
        const c = await post('/canjes', { beneficio_id: b.id });
        ctx.actualizarUsuario({ puntos: c.puntos_restantes ?? Math.max(0, Number(ctx.usuario()?.puntos || 0) - b.puntos) });
        toast(`¡Listo! Tu cupón es ${c.codigo}. Lo encontrás en “Mis cupones”.`, 'ok', 8000);
        ctx.ir('cupones');
      } catch (err) {
        toastError(err, 'No se pudo canjear');
        cargar();
      }
    });
  }

  cargar();
}

/* ================================================================ Cupones */

function renderCupones(main, ctx) {
  const zona = h('div', {});
  main.append(tituloSeccion('Mis cupones', 'Mostrá el código en el negocio para usar tu beneficio.'), zona);

  cargarEn(zona, () => get('/canjes/mios'), (r) => {
    const cupones = lista(r).slice().sort((a, b) =>
      Number(b.estado === 'DISPONIBLE') - Number(a.estado === 'DISPONIBLE') || String(b.creado_en || '').localeCompare(String(a.creado_en || '')));
    if (!cupones.length) {
      estadoVacio(zona, 'Todavía no canjeaste ningún beneficio.', { ic: 'ticket', accion: boton('Ver beneficios', { clase: 'btn-primario', icono: 'regalo', on: () => ctx.ir('beneficios') }) });
      return;
    }
    zona.append(h('div', { class: 'grilla' }, cupones.map((c) => h('article', { class: 'item cupon' },
      h('div', { class: 'fila entre' }, h('h3', { class: 'crecer' }, c.beneficio?.titulo || 'Beneficio'), badgeEstado(c.estado)),
      h('div', { class: 'meta' }, h('span', {}, c.beneficio?.negocio_nombre || '')),
      h('div', { class: 'fila entre mt-1' },
        h('span', { class: 'cupon-codigo', style: c.estado === 'DISPONIBLE' ? null : { textDecoration: 'line-through', opacity: 0.6 } }, c.codigo),
        c.estado === 'DISPONIBLE' ? boton('', { clase: 'btn-fantasma btn-icono', icono: 'copiar', etiqueta: 'Copiar código', title: 'Copiar código', on: () => copiar(c.codigo) }) : null),
      h('dl', {},
        h('dt', {}, 'Canjeado'), h('dd', {}, fecha(c.creado_en)),
        c.estado === 'USADO' ? [h('dt', {}, 'Usado'), h('dd', {}, fecha(c.usado_en))] : [h('dt', {}, 'Vence'), h('dd', {}, fecha(c.vence_en))],
        h('dt', {}, 'Puntos'), h('dd', {}, numero(c.puntos)))))));
  }, 'Cargando tus cupones…');
}

/* ================================================================ Visitas */

function renderVisitas(main) {
  const zona = h('div', {});
  main.append(tituloSeccion('Mis visitas', 'Los lugares que ya visitaste y los puntos que ganaste.'), zona);

  cargarEn(zona, () => get('/visitas/mias'), (r) => {
    const visitas = lista(r);
    if (!visitas.length) {
      vaciar(zona).append(avisoApp('Todavía no visitaste ningún lugar. Las visitas se hacen con la app, estando en el lugar.'));
      return;
    }
    const total = visitas.reduce((s, v) => s + Number(v.puntos || 0), 0);
    zona.append(
      h('p', { class: 'texto-2' }, `${numero(visitas.length)} ${visitas.length === 1 ? 'lugar visitado' : 'lugares visitados'} · ${numero(total)} puntos ganados.`),
      h('ol', { class: 'ranking' }, visitas.map((v) => h('li', {},
        h('span', { class: 'pos', 'aria-hidden': 'true' }, icono('checkCirculo')),
        h('span', { class: 'nombre' }, v.lugar_nombre, h('br'), h('span', { class: 'texto-chico texto-2' }, fecha(v.fecha))),
        h('span', { class: 'pts' }, `+${numero(v.puntos)}`, h('span', { class: 'texto-chico texto-2' }, ' pts'))))));
  }, 'Cargando tus visitas…');
}

/* ================================================================ Recomendaciones */

function renderRecomendaciones(main) {
  const zona = h('div', {});
  main.append(tituloSeccion('Recomendaciones de residentes', 'Lugares que los vecinos de San Salvador de Jujuy te recomiendan.'), zona);

  cargarEn(zona, () => get('/recomendaciones'), (r) => {
    const recs = lista(r);
    if (!recs.length) { estadoVacio(zona, 'Todavía no hay recomendaciones publicadas.', { ic: 'mensaje' }); return; }
    zona.append(h('div', { class: 'grilla' }, recs.map((rec) => h('article', { class: 'item' },
      h('h3', {}, rec.titulo),
      h('div', { class: 'meta' }, badge(rec.categoria || 'Otro', 'badge-info'), h('span', {}, fecha(rec.fecha))),
      h('p', { class: 'descripcion' }, rec.descripcion),
      rec.autor_nombre ? h('p', { class: 'texto-chico texto-2 sin-margen' }, `Recomendado por ${rec.autor_nombre}`) : null))));
  }, 'Cargando recomendaciones…');
}
