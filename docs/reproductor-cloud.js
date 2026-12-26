/*
 * DaVE Player — Cuenta y biblioteca en la nube para el reproductor web.
 *
 * Cliente ligero sin SDKs externos: habla directamente con Firebase
 * Authentication (Identity Toolkit REST) y Cloud Firestore (REST) del mismo
 * proyecto que la app Android (`daveplayer-51e85`). La sesión se guarda en
 * localStorage y la biblioteca (solo metadatos) en `users/{uid}.webLibrary`.
 * Los archivos de audio nunca se suben.
 */
(function (root) {
  'use strict';

  var Core = root.DavePlayerCore;
  if (!Core) {
    if (root.console) root.console.error('DaVE Player: falta reproductor-core.js para el cliente de cuenta');
    return;
  }

  var API_KEY = 'AIzaSyD9VD2sU1njeDKfS1EeJnkDAUFmQxpQY2Y';
  var PROJECT_ID = 'daveplayer-51e85';
  var AUTH_BASE = 'https://identitytoolkit.googleapis.com/v1';
  var TOKEN_URL = 'https://securetoken.googleapis.com/v1/token';
  var FIRESTORE_BASE = 'https://firestore.googleapis.com/v1/projects/' + PROJECT_ID + '/databases/(default)/documents';
  var STORAGE_KEY = 'dave_web_auth_v1';
  var CREATOR_EMAIL = 'davidchaparro780@gmail.com';
  var REFRESH_MARGIN_MS = 90 * 1000;
  var AUTH_DEAD_CODES = ['TOKEN_EXPIRED', 'INVALID_REFRESH_TOKEN', 'USER_NOT_FOUND', 'INVALID_GRANT', 'MISSING_REFRESH_TOKEN', 'AUTH_REQUIRED'];

  function cloudError(code, status) {
    var err = new Error(code || 'CLOUD_ERROR');
    err.code = code || 'CLOUD_ERROR';
    if (status) err.status = status;
    return err;
  }

  function safeParseJson(text) {
    try { return text ? JSON.parse(text) : null; } catch (err) { return null; }
  }

  function apiError(data, status) {
    var rawError = data && data.error;
    var message = rawError && typeof rawError === 'object' && rawError.message ? String(rawError.message) : '';
    if (!message && typeof rawError === 'string') message = rawError;
    var description = data && typeof data.error_description === 'string' ? String(data.error_description) : '';
    var statusText = rawError && typeof rawError === 'object' && rawError.status ? String(rawError.status) : '';
    if (status >= 500) return cloudError('SERVER_ERROR', status);
    if (status === 404 || statusText === 'NOT_FOUND') return cloudError('NOT_FOUND', status);
    if (status === 403 || statusText === 'PERMISSION_DENIED') return cloudError('PERMISSION_DENIED', status);
    if (status === 401 || statusText === 'UNAUTHENTICATED') return cloudError('AUTH_REQUIRED', status);
    if (/longer than|exceeds|1048487|1048576/i.test(message)) return cloudError('LIBRARY_TOO_LARGE', status);
    if (status === 409 || statusText === 'ALREADY_EXISTS') return cloudError('ALREADY_EXISTS', status);
    var combined = (message + ' ' + description).toUpperCase();
    var known = combined.match(/\b(TOKEN_EXPIRED|INVALID_REFRESH_TOKEN|USER_DISABLED|USER_NOT_FOUND|EMAIL_EXISTS|EMAIL_NOT_FOUND|INVALID_PASSWORD|INVALID_LOGIN_CREDENTIALS|INVALID_EMAIL|MISSING_EMAIL|MISSING_PASSWORD|WEAK_PASSWORD|TOO_MANY_ATTEMPTS_TRY_LATER|QUOTA_EXCEEDED|RESET_PASSWORD_EXCEED_LIMIT|API_KEY_INVALID|API_KEY_HTTP_REFERRER_BLOCKED|UNAUTHORIZED_DOMAIN|OPERATION_NOT_ALLOWED|PASSWORD_LOGIN_DISABLED)\b/);
    if (known) return cloudError(known[1], status);
    if (/^invalid[_\s]grant$/i.test(message.trim())) return cloudError('INVALID_REFRESH_TOKEN', status);
    var code = message.split(/[\s:]+/)[0];
    if (!code || !/^[A-Za-z0-9_]+$/.test(code)) return cloudError(status === 400 ? 'BAD_REQUEST' : 'HTTP_' + status, status);
    return cloudError(code, status);
  }

  function requestJson(url, options) {
    if (typeof root.fetch !== 'function') return Promise.reject(cloudError('NETWORK_ERROR'));
    return root.fetch(url, options).then(function (response) {
      return response.text().then(function (text) {
        var data = safeParseJson(text);
        if (!response.ok) throw apiError(data, response.status);
        return data || {};
      });
    }, function () {
      throw cloudError('NETWORK_ERROR');
    });
  }

  function postJson(url, body) {
    return requestJson(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    });
  }

  function decodeJwtPayload(token) {
    if (!token || typeof token !== 'string') return null;
    var parts = token.split('.');
    if (parts.length < 2) return null;
    try {
      var base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
      while (base64.length % 4) base64 += '=';
      var binary = root.atob(base64);
      var encoded = '';
      for (var i = 0; i < binary.length; i++) {
        encoded += '%' + ('00' + binary.charCodeAt(i).toString(16)).slice(-2);
      }
      return JSON.parse(decodeURIComponent(encoded));
    } catch (err) {
      return null;
    }
  }

  function publicUser(session) {
    if (!session) return null;
    return {
      uid: session.uid,
      email: session.email,
      emailVerified: session.emailVerified === true,
      displayName: session.displayName || '',
      isCreator: session.isCreator === true
    };
  }

  function sessionFromAuthResponse(data, previous) {
    var idToken = data.idToken || data.id_token || '';
    var refreshToken = data.refreshToken || data.refresh_token || '';
    var expiresIn = Number(data.expiresIn || data.expires_in || 3600);
    if (!isFinite(expiresIn) || expiresIn <= 0) expiresIn = 3600;
    var claims = decodeJwtPayload(idToken) || {};
    var uid = data.localId || data.user_id || claims.user_id || claims.sub || (previous && previous.uid) || '';
    var email = Core.normalizeEmail(data.email || claims.email || (previous && previous.email) || '');
    var verified = claims.email_verified === true;
    return {
      uid: uid,
      email: email,
      emailVerified: verified,
      isCreator: verified && email === CREATOR_EMAIL,
      displayName: (previous && previous.displayName) || '',
      idToken: idToken,
      refreshToken: refreshToken,
      expiresAt: Date.now() + expiresIn * 1000
    };
  }

  function readStored() {
    try {
      var raw = root.localStorage.getItem(STORAGE_KEY);
      if (!raw) return null;
      var obj = JSON.parse(raw);
      if (!obj || typeof obj.refreshToken !== 'string' || !obj.refreshToken) return null;
      return {
        uid: typeof obj.uid === 'string' ? obj.uid : '',
        email: typeof obj.email === 'string' ? obj.email : '',
        displayName: typeof obj.displayName === 'string' ? obj.displayName : '',
        refreshToken: obj.refreshToken
      };
    } catch (err) {
      return null;
    }
  }

  function writeStored(session) {
    try {
      if (!session) {
        root.localStorage.removeItem(STORAGE_KEY);
        return;
      }
      root.localStorage.setItem(STORAGE_KEY, JSON.stringify({
        uid: session.uid,
        email: session.email,
        displayName: session.displayName || '',
        refreshToken: session.refreshToken
      }));
    } catch (err) {
      // Almacenamiento bloqueado: la sesión sigue activa en memoria.
    }
  }

  function createClient() {
    var session = null;
    var docExists = false;

    function isSignedIn() {
      return !!session && !!session.uid && !!session.idToken;
    }

    function hasStoredSession() {
      return !!readStored();
    }

    function currentUser() {
      return isSignedIn() ? publicUser(session) : null;
    }

    function refreshTokens() {
      var stored = readStored();
      var refreshToken = (session && session.refreshToken) || (stored && stored.refreshToken) || '';
      if (!refreshToken) {
        session = null;
        return Promise.reject(cloudError('AUTH_REQUIRED'));
      }
      var body = 'grant_type=refresh_token&refresh_token=' + encodeURIComponent(refreshToken);
      return requestJson(TOKEN_URL + '?key=' + encodeURIComponent(API_KEY), {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: body
      }).then(function (data) {
        var next = sessionFromAuthResponse(data, session || stored);
        if (!next.idToken || !next.refreshToken || !next.uid) throw cloudError('AUTH_REQUIRED');
        session = next;
        writeStored(session);
        return session;
      }, function (err) {
        if (err && (AUTH_DEAD_CODES.indexOf(err.code) !== -1 || err.code === 'USER_DISABLED')) {
          session = null;
          writeStored(null);
        }
        throw err;
      });
    }

    function ensureToken(force) {
      if (!session) {
        if (!readStored()) return Promise.reject(cloudError('AUTH_REQUIRED'));
        return refreshTokens();
      }
      if (!force && session.idToken && Date.now() < session.expiresAt - REFRESH_MARGIN_MS) return Promise.resolve(session);
      return refreshTokens();
    }

    function firestoreFetch(path, options, allowNotFound) {
      options = options || {};
      var retried = false;
      function run(force) {
        return ensureToken(force).then(function (s) {
          var headers = { Authorization: 'Bearer ' + s.idToken };
          if (options.body) headers['Content-Type'] = 'application/json';
          var fetchOptions = {
            method: options.method || 'GET',
            headers: headers,
            body: options.body
          };
          if (options.keepalive === true) fetchOptions.keepalive = true;
          return root.fetch(FIRESTORE_BASE + '/' + path, fetchOptions).then(function (response) {
            return response.text().then(function (text) {
              var data = safeParseJson(text);
              if (!response.ok) {
                var err = apiError(data, response.status);
                if (err.code === 'AUTH_REQUIRED' && !retried) {
                  retried = true;
                  return run(true);
                }
                throw err;
              }
              return data || {};
            });
          }, function () {
            throw cloudError('NETWORK_ERROR');
          });
        });
      }
      return run(false).then(function (data) {
        return { exists: true, data: data };
      }, function (err) {
        if (allowNotFound && err && err.code === 'NOT_FOUND') return { exists: false, data: null };
        throw err;
      });
    }

    function fieldString(fields, name) {
      var field = fields && fields[name];
      return field && typeof field.stringValue === 'string' ? field.stringValue : null;
    }

    function fieldBool(fields, name) {
      var field = fields && fields[name];
      return !!(field && field.booleanValue === true);
    }

    /** Comprueba bloqueo/inhabilitación y devuelve la biblioteca web guardada en el perfil. */
    function loadAccount() {
      return ensureToken(false).then(function (s) {
        var uid = encodeURIComponent(s.uid);
        return Promise.all([
          firestoreFetch('users/' + uid, { method: 'GET' }, true),
          firestoreFetch('account_locks/' + uid, { method: 'GET' }, true).catch(function (err) {
            // Reglas antiguas sin account_locks: se usa solo el perfil, igual que la app.
            if (err && err.code === 'PERMISSION_DENIED') return { exists: false, data: null };
            throw err;
          })
        ]).then(function (results) {
          var doc = results[0];
          var lock = results[1];
          var fields = doc.exists && doc.data ? doc.data.fields : null;
          var disabled = !!(lock && lock.exists) || fieldBool(fields, 'disabled');
          if (disabled) throw cloudError('ACCOUNT_DISABLED');
          docExists = !!(doc && doc.exists);
          return {
            libraryRaw: fieldString(fields, 'webLibrary'),
            exists: docExists
          };
        });
      });
    }

    function authenticate(path, email, password) {
      return postJson(AUTH_BASE + '/' + path + '?key=' + encodeURIComponent(API_KEY), {
        email: email,
        password: password,
        returnSecureToken: true
      }).then(function (data) {
        var next = sessionFromAuthResponse(data);
        if (!next.idToken || !next.refreshToken || !next.uid) throw cloudError('AUTH_REQUIRED');
        session = next;
        return loadAccount().then(function (account) {
          writeStored(session);
          return { user: publicUser(session), libraryRaw: account.libraryRaw, exists: account.exists };
        }, function (err) {
          session = null;
          throw err;
        });
      });
    }

    function signIn(email, password) {
      return authenticate('accounts:signInWithPassword', Core.normalizeEmail(email), password);
    }

    function sendVerificationEmail() {
      return ensureToken(false).then(function (s) {
        return postJson(AUTH_BASE + '/accounts:sendOobCode?key=' + encodeURIComponent(API_KEY), {
          requestType: 'VERIFY_EMAIL',
          idToken: s.idToken
        });
      });
    }

    function signUp(email, password) {
      return authenticate('accounts:signUp', Core.normalizeEmail(email), password).then(function (result) {
        return sendVerificationEmail().then(function () {
          result.verificationSent = true;
          return result;
        }, function () {
          result.verificationSent = false;
          return result;
        });
      });
    }

    function sendPasswordReset(email) {
      return postJson(AUTH_BASE + '/accounts:sendOobCode?key=' + encodeURIComponent(API_KEY), {
        requestType: 'PASSWORD_RESET',
        email: Core.normalizeEmail(email)
      });
    }

    /** Fuerza un ID token nuevo (para reflejar la verificación de correo en los claims). */
    function refreshSession() {
      return refreshTokens().then(function (s) {
        return publicUser(s);
      });
    }

    /** Restaura la sesión guardada; devuelve null si ya no es válida. */
    function restore() {
      if (!readStored()) return Promise.resolve(null);
      return refreshTokens().then(function () {
        return loadAccount().then(function (account) {
          return { user: publicUser(session), libraryRaw: account.libraryRaw, exists: account.exists, restored: true };
        }, function (err) {
          if (err && err.code === 'ACCOUNT_DISABLED') {
            session = null;
            docExists = false;
            writeStored(null);
            throw err;
          }
          // Se conserva el refresh token guardado para poder reintentar sin conexión.
          session = null;
          docExists = false;
          throw err;
        });
      }, function (err) {
        if (err && err.code === 'USER_DISABLED') {
          session = null;
          writeStored(null);
          throw cloudError('ACCOUNT_DISABLED');
        }
        throw err;
      }).catch(function (err) {
        if (err && err.code === 'ACCOUNT_DISABLED') {
          session = null;
          docExists = false;
          writeStored(null);
          throw err;
        }
        if (err && (AUTH_DEAD_CODES.indexOf(err.code) !== -1)) return null;
        throw err;
      });
    }

    function signOut() {
      session = null;
      docExists = false;
      writeStored(null);
    }

    /** Guarda la biblioteca (JSON ya serializado) en `users/{uid}.webLibrary`. */
    function saveWebLibrary(jsonString, keepalive) {
      return ensureToken(false).then(function (s) {
        var fields = {
          webLibrary: { stringValue: String(jsonString) },
          isCreator: { booleanValue: s.isCreator === true },
          emailVerified: { booleanValue: s.emailVerified === true },
          isGuest: { booleanValue: false },
          email: { stringValue: s.email }
        };
        var mask = ['webLibrary', 'isCreator', 'emailVerified', 'isGuest', 'email'];
        if (!docExists) {
          var displayName = s.displayName || (s.email ? s.email.split('@')[0] : 'Usuario');
          fields.displayName = { stringValue: String(displayName).slice(0, 120) };
          fields.createdAt = { integerValue: String(Date.now()) };
          fields.lastSeenAt = { integerValue: String(Date.now()) };
          mask.push('displayName', 'createdAt', 'lastSeenAt');
        }
        var query = mask.map(function (name) { return 'updateMask.fieldPaths=' + encodeURIComponent(name); }).join('&');
        return firestoreFetch('users/' + encodeURIComponent(s.uid) + '?' + query, {
          method: 'PATCH',
          body: JSON.stringify({ fields: fields }),
          keepalive: keepalive === true
        }).then(function () {
          docExists = true;
        });
      });
    }

    /** Relee el perfil y el estado de bloqueo de la cuenta (para validar permisos). */
    function reloadAccount() {
      return ensureToken(false).then(function () {
        return loadAccount();
      }).then(function (account) {
        return { user: publicUser(session), libraryRaw: account.libraryRaw, exists: account.exists };
      });
    }

    /** Identidad guardada en este navegador (para reintentar sin conexión). */
    function storedAccount() {
      var stored = readStored();
      if (!stored) return null;
      return { uid: stored.uid, email: stored.email, displayName: stored.displayName };
    }

    return {
      isSignedIn: isSignedIn,
      hasStoredSession: hasStoredSession,
      currentUser: currentUser,
      storedAccount: storedAccount,
      signIn: signIn,
      signUp: signUp,
      restore: restore,
      signOut: signOut,
      refreshSession: refreshSession,
      sendVerificationEmail: sendVerificationEmail,
      sendPasswordReset: sendPasswordReset,
      saveWebLibrary: saveWebLibrary,
      reloadAccount: reloadAccount
    };
  }

  root.DaveCloud = {
    create: createClient,
    STORAGE_KEY: STORAGE_KEY,
    API_KEY: API_KEY,
    PROJECT_ID: PROJECT_ID
  };
})(typeof globalThis !== 'undefined' ? globalThis : this);
