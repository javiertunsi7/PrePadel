// Parte del service worker que recibe el aviso del partido con la app cerrada.
// Lo carga el service worker generado (vite.config.ts → workbox.importScripts).

self.addEventListener('push', (event) => {
  let data = {};
  try {
    data = event.data ? event.data.json() : {};
  } catch {
    // aviso sin contenido legible: se enseña el texto por defecto
  }
  event.waitUntil(
    self.registration.showNotification(data.title || 'Toca calentar', {
      body: data.body || 'Tu partido empieza pronto. Diez minutos de calentamiento y a la pista.',
      icon: '/icons/icon-192.png',
      // Misma etiqueta que el aviso de la app abierta: si llegan los dos, se ve uno solo.
      tag: 'prepadel-partido',
      data: { url: appUrl(data.url) },
    }),
  );
});

// Solo direcciones de la propia app: un aviso no puede llevar a otra web,
// tampoco con «//otra-web», que también empieza por «/».
function appUrl(url) {
  try {
    const target = new URL(typeof url === 'string' ? url : '/', self.location.origin);
    return target.origin === self.location.origin ? target.pathname + target.search + target.hash : '/';
  } catch {
    return '/';
  }
}

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const url = (event.notification.data && event.notification.data.url) || '/';
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((windows) => {
      const open = windows.find((client) => 'focus' in client);
      return open ? open.focus() : self.clients.openWindow(url);
    }),
  );
});
