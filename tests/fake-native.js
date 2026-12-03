// Puente nativo simulado: hace creer a la página que corre dentro de la app Android
// y anota las llamadas a los plugins para poder comprobarlas.
function fakeNativeBridge(capture) {
  window.androidBridge = { postMessage() {} };
  // "capture" imita lo que guarda Android: avisos capturados, permiso y apps instaladas
  window.__native = {
    calls: [], listeners: {},
    captured: capture.captured || [], captureEnabled: !!capture.enabled, watched: [],
    apps: capture.apps || [],
    // Aviso propio: activado y permiso (granted | prompt | denied); qué responde Android al pedirlo
    notify: capture.notify || { enabled: true, permission: 'prompt' },
    notifyAnswer: capture.notifyAnswer || 'granted',
    // Simula que la app se abrió tocando el aviso (Android guarda el evento hasta que la página escucha)
    openReviewOnStart: !!capture.openReviewOnStart,
    // Widget «Para gastar»: cuántos hay puestos y si el teléfono deja ponerlo desde la app;
    // openAddOnStart: la app se abrió tocando el widget
    widget: { installed: capture.widgetInstalled || 0, installedRing: 0, canPin: capture.widgetCanPin !== false },
    openAddOnStart: !!capture.openAddOnStart,
    // Lo que guardó Android del último cierre por error (null si no hubo)
    lastCrash: capture.lastCrash || null,
  };
  const promise = { rtype: 'promise' };
  window.Capacitor = {
    PluginHeaders: [
      { name: 'App', methods: [{ name: 'addListener' }, { name: 'removeListener' }, { name: 'getInfo', ...promise }, { name: 'minimizeApp', ...promise }] },
      { name: 'Filesystem', methods: [{ name: 'writeFile', ...promise }] },
      { name: 'Share', methods: [{ name: 'share', ...promise }] },
      {
        name: 'PaymentCapture',
        methods: [{ name: 'addListener' }, { name: 'removeListener' }].concat(
          ['getStatus', 'listApps', 'setWatched', 'openAccessSettings', 'openAppInfo', 'getCaptured', 'removeCaptured',
            'setNotifyEnabled', 'requestNotifyPermission', 'openNotifySettings'].map((name) => ({ name, ...promise }))
        ),
      },
      {
        name: 'BudgetWidget',
        methods: [{ name: 'addListener' }, { name: 'removeListener' }].concat(
          ['update', 'getStatus', 'requestPin'].map((name) => ({ name, ...promise }))
        ),
      },
      { name: 'Diagnostics', methods: ['getLastCrash', 'clearLastCrash'].map((name) => ({ name, ...promise })) },
    ],
    nativePromise(plugin, method, options) {
      window.__native.calls.push({ plugin, method, options });
      if (plugin === 'App' && method === 'getInfo') return Promise.resolve({ version: '1.0', build: '7' });
      if (plugin === 'Filesystem' && method === 'writeFile') return Promise.resolve({ uri: 'file:///cache/' + options.path });
      if (plugin === 'Share' && window.__native.shareFails) return Promise.reject(new Error(window.__native.shareFails));
      if (plugin === 'PaymentCapture') {
        const st = window.__native;
        if (method === 'getStatus') return Promise.resolve({ enabled: st.captureEnabled, watched: st.watched, androidVersion: 34, notify: { ...st.notify } });
        if (method === 'setNotifyEnabled') { st.notify.enabled = options.enabled; return Promise.resolve({ ...st.notify }); }
        if (method === 'requestNotifyPermission') {
          st.notify.enabled = true;
          if (st.notify.permission === 'prompt') st.notify.permission = st.notifyAnswer;
          return Promise.resolve({ ...st.notify });
        }
        if (method === 'listApps') return Promise.resolve({ apps: st.apps });
        if (method === 'setWatched') st.watched = options.packages;
        if (method === 'getCaptured') return Promise.resolve({ items: st.captured.slice() });
        if (method === 'removeCaptured') {
          if (st.removeFails) return Promise.reject(new Error('fallo simulado'));
          st.captured = st.captured.filter((i) => !options.ids.includes(i.id));
        }
      }
      if (plugin === 'Diagnostics') {
        if (method === 'getLastCrash') return Promise.resolve(window.__native.lastCrash ? { text: window.__native.lastCrash } : {});
        if (method === 'clearLastCrash') { window.__native.lastCrash = null; return Promise.resolve({}); }
      }
      if (plugin === 'BudgetWidget') {
        const w = window.__native.widget;
        if (method === 'getStatus') return Promise.resolve({ installed: w.installed, installedRing: w.installedRing, canPin: w.canPin, ...(capture.widgetDiag || {}) });
        // Como si la persona aceptara la ventana de Android
        if (method === 'requestPin') {
          // widgetDecline: la persona cierra la ventana sin aceptar
          if (w.canPin && !capture.widgetDecline) {
            if (options && options.kind === 'ring') w.installedRing++;
            else w.installed++;
          }
          return Promise.resolve({ installed: w.installed, installedRing: w.installedRing, canPin: w.canPin, requested: w.canPin });
        }
      }
      return Promise.resolve({});
    },
    nativeCallback(plugin, method, options, callback) {
      window.__native.calls.push({ plugin, method, options });
      if (method === 'addListener') {
        // Puede haber varios para el mismo evento: se llaman todos
        const key = plugin + ':' + options.eventName, prev = window.__native.listeners[key];
        window.__native.listeners[key] = prev ? (data) => { prev(data); callback(data); } : callback;
        if (plugin === 'PaymentCapture' && options.eventName === 'openReview' && window.__native.openReviewOnStart) {
          window.__native.openReviewOnStart = false;
          setTimeout(() => callback({}), 0);
        }
        if (plugin === 'BudgetWidget' && options.eventName === 'openAdd' && window.__native.openAddOnStart) {
          window.__native.openAddOnStart = false;
          setTimeout(() => callback({}), 0);
        }
      }
      return 'callback-1';
    },
  };
}

module.exports = { fakeNativeBridge };
