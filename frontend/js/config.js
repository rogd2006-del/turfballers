// The only deployment setting: where the backend lives when the site is not on localhost.
// Change this to your own backend address (it must be HTTPS) before deploying.
window.TB_CONFIG = {
  apiBase: ['localhost', '127.0.0.1'].includes(window.location.hostname)
    ? 'http://localhost:8080/api'
    : 'https://turfballers-api-v2.onrender.com/api'
};
