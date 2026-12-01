// ===== NUEVO: utilidades de validación =====
const Validator = {
    // Marca un campo en rojo y muestra el mensaje debajo
    markInvalid(input, message) {
        input.classList.add('is-invalid');

        let feedback = input.parentElement.querySelector('.invalid-feedback');
        if (!feedback) {
            feedback = document.createElement('div');
            feedback.className = 'invalid-feedback';
            input.insertAdjacentElement('afterend', feedback);
        }
        feedback.textContent = message;
    },

    // Quita el estado de error de un campo
    clearInvalid(input) {
        input.classList.remove('is-invalid');
        const feedback = input.parentElement.querySelector('.invalid-feedback');
        if (feedback) feedback.remove();
    },

    // Valida una lista de ids. Devuelve true si todos son válidos
    validateFields(ids) {
        let valid = true;
        let firstInvalid = null;

        ids.forEach(id => {
            const input = document.getElementById(id);
            if (!input) return;

            const value = input.value.trim();

            if (!value) {
                this.markInvalid(input, 'Este campo es obligatorio');
                valid = false;
                if (!firstInvalid) firstInvalid = input;
            } else if (input.type === 'email' && !input.checkValidity()) {
                this.markInvalid(input, 'Ingrese un correo válido');
                valid = false;
                if (!firstInvalid) firstInvalid = input;
            } else {
                this.clearInvalid(input);
            }
        });

        if (firstInvalid) firstInvalid.focus();
        return valid;
    },

    // Quita el error automáticamente cuando el usuario empieza a escribir
    attachLiveClear(ids) {
        ids.forEach(id => {
            const input = document.getElementById(id);
            if (input) {
                input.addEventListener('input', () => this.clearInvalid(input));
            }
        });
    },

    // Limpia todos los errores de un contenedor (modal o formulario)
    clearAll(container) {
        if (!container) return;
        container.querySelectorAll('.is-invalid').forEach(input => this.clearInvalid(input));
    }
};

// Auth utility functions
const Auth = {
    async login(username, password) {
        try {
            const formData = new URLSearchParams();
            formData.append('username', username);
            formData.append('password', password);

            const response = await fetch('/api/auth/login', {
                method: 'POST',
                headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
                body: formData,
                credentials: 'same-origin'
            });

            const data = await response.json();
            if (response.ok) {
                return { success: true, data };
            } else {
                return { success: false, message: data.mensaje || 'Credenciales incorrectas' };
            }
        } catch (error) {
            console.error('Error during login:', error);
            return { success: false, message: 'Error de conexión' };
        }
    },

    async register(userData) {
        try {
            const response = await fetch('/api/auth/registro', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(userData),
                credentials: 'same-origin'
            });

            const data = await response.json();
            if (response.ok) {
                return { success: true, data };
            } else {
                return { success: false, message: data.mensaje || 'Error en el registro' };
            }
        } catch (error) {
            console.error('Error during registration:', error);
            return { success: false, message: 'Error de conexión' };
        }
    },

    async getCurrentUser() {
        try {
            const response = await fetch('/api/auth/me', { credentials: 'same-origin' });
            if (response.ok) {
                const data = await response.json();
                return { success: true, data };
            }
            return { success: false, data: null };
        } catch (error) {
            console.error('Error getting current user:', error);
            return { success: false, data: null };
        }
    },

    async logout() {
        try {
            await fetch('/api/auth/logout', {
                method: 'POST',
                credentials: 'same-origin'
            });
        } catch (error) {
            console.error('Error during logout:', error);
        }
        window.location.href = '/';
    },

    async isAuthenticated() {
        const result = await this.getCurrentUser();
        return result.success;
    },

    redirectBasedOnRole(rol) {
        switch (rol) {
            case 'ROLE_CLIENTE':
                window.location.href = '/dashboard/perfil';
                break;
            case 'ROLE_VETERINARIO':
                window.location.href = '/dashboard/perfil-medico';
                break;
            case 'ROLE_ADMIN':
                window.location.href = '/dashboard/admin';
                break;
            default:
                window.location.href = '/';
        }
    }
};

/* ------------------------------------------------------------------ */
/* Validación de los formularios de las páginas /login y /register     */
/* ------------------------------------------------------------------ */

// Sólo letras (con tildes y ñ), espacios, apóstrofes y guiones.
const PATRON_SOLO_LETRAS = /^[\p{L}]+(?:[ '\-][\p{L}]+)*$/u;
const PATRON_EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const PATRON_DNI = /^\d{8}$/;
const PATRON_TELEFONO = /^9\d{8}$/;

function valorCampo(id) {
    const campo = document.getElementById(id);
    return campo ? campo.value.trim() : '';
}

function mostrarErrorCampo(id, mensaje) {
    const campo = document.getElementById(id);
    const error = document.getElementById(id + '-error');
    if (campo) {
        campo.classList.remove('border-slate-200');
        campo.classList.add('border-red-400', 'focus:border-red-400', 'focus:ring-red-200');
        campo.setAttribute('aria-invalid', 'true');
    }
    if (error) {
        error.textContent = mensaje;
        error.classList.remove('hidden');
    }
}

function limpiarErrorCampo(id) {
    const campo = document.getElementById(id);
    const error = document.getElementById(id + '-error');
    if (campo) {
        campo.classList.remove('border-red-400', 'focus:border-red-400', 'focus:ring-red-200');
        campo.classList.add('border-slate-200');
        campo.removeAttribute('aria-invalid');
    }
    if (error) {
        error.textContent = '';
        error.classList.add('hidden');
    }
}

function limpiarErrores(formulario) {
    formulario.querySelectorAll('p[id$="-error"]').forEach(function (error) {
        const id = error.id.replace(/-error$/, '');
        limpiarErrorCampo(id);
    });
}

function mostrarAlerta(id, mensaje, tipo) {
    const alerta = document.getElementById(id);
    if (!alerta) {
        return;
    }
    alerta.className = 'mb-5 rounded-xl border px-4 py-3 text-sm font-semibold';
    alerta.classList.add(tipo === 'success'
        ? 'bg-emerald-50'
        : 'bg-red-50');
    alerta.classList.add(tipo === 'success'
        ? 'border-emerald-200'
        : 'border-red-200');
    alerta.classList.add(tipo === 'success'
        ? 'text-emerald-700'
        : 'text-red-700');
    alerta.textContent = mensaje;
}

function ocultarAlerta(id) {
    const alerta = document.getElementById(id);
    if (alerta) {
        alerta.textContent = '';
        alerta.className = 'hidden mb-5 rounded-xl px-4 py-3 text-sm font-semibold';
    }
}

function validarNombres(id, etiqueta) {
    const valor = valorCampo(id);
    if (!valor) {
        mostrarErrorCampo(id, 'Ingresa tus ' + etiqueta);
        return false;
    }
    if (!PATRON_SOLO_LETRAS.test(valor)) {
        mostrarErrorCampo(id, 'Solo se permiten letras, tildes, ñ, espacios, apóstrofes o guiones');
        return false;
    }
    if (valor.length < 2 || valor.length > 60) {
        mostrarErrorCampo(id, 'Debe tener entre 2 y 60 caracteres');
        return false;
    }
    limpiarErrorCampo(id);
    return true;
}

function validarLogin() {
    let valido = true;

    const email = valorCampo('login-email');
    if (!email) {
        mostrarErrorCampo('login-email', 'El correo electrónico es obligatorio');
        valido = false;
    } else if (!PATRON_EMAIL.test(email)) {
        mostrarErrorCampo('login-email', 'Ingresa un correo electrónico válido');
        valido = false;
    } else {
        limpiarErrorCampo('login-email');
    }

    if (!valorCampo('login-password')) {
        mostrarErrorCampo('login-password', 'La contraseña es obligatoria');
        valido = false;
    } else {
        limpiarErrorCampo('login-password');
    }

    return valido;
}

function validarRegistro() {
    let valido = true;

    valido = validarNombres('reg-nombres', 'nombres') && valido;
    valido = validarNombres('reg-apellidos', 'apellidos') && valido;

    const correo = valorCampo('reg-email');
    if (!correo) {
        mostrarErrorCampo('reg-email', 'El correo electrónico es obligatorio');
        valido = false;
    } else if (!PATRON_EMAIL.test(correo)) {
        mostrarErrorCampo('reg-email', 'Ingresa un correo electrónico válido');
        valido = false;
    } else {
        limpiarErrorCampo('reg-email');
    }

    const password = document.getElementById('reg-password');
    if (!password || !password.value) {
        mostrarErrorCampo('reg-password', 'La contraseña es obligatoria');
        valido = false;
    } else if (password.value.length < 8) {
        mostrarErrorCampo('reg-password', 'La contraseña debe tener al menos 8 caracteres');
        valido = false;
    } else if (password.value.length > 72) {
        mostrarErrorCampo('reg-password', 'La contraseña no puede superar los 72 caracteres');
        valido = false;
    } else {
        limpiarErrorCampo('reg-password');
    }

    const dni = valorCampo('reg-dni').replace(/\s+/g, '');
    if (!dni) {
        mostrarErrorCampo('reg-dni', 'El DNI es obligatorio');
        valido = false;
    } else if (!PATRON_DNI.test(dni)) {
        mostrarErrorCampo('reg-dni', 'El DNI debe tener exactamente 8 dígitos');
        valido = false;
    } else {
        limpiarErrorCampo('reg-dni');
    }

    const telefono = valorCampo('reg-telefono').replace(/\s+/g, '');
    if (telefono && !PATRON_TELEFONO.test(telefono)) {
        mostrarErrorCampo('reg-telefono', 'El teléfono debe tener 9 dígitos y empezar por 9');
        valido = false;
    } else {
        limpiarErrorCampo('reg-telefono');
    }

    const direccion = valorCampo('reg-direccion');
    if (direccion && (direccion.length < 5 || direccion.length > 150)) {
        mostrarErrorCampo('reg-direccion', 'La dirección debe tener entre 5 y 150 caracteres');
        valido = false;
    } else {
        limpiarErrorCampo('reg-direccion');
    }

    return valido;
}

document.addEventListener('DOMContentLoaded', function() {

    const params = new URLSearchParams(window.location.search);

    /* Enlaces antiguos (/?login=true) siguen llevando a la página de login. */
    if (params.get('login') === 'true') {
        window.location.replace('/login');
        return;
    }

    if (params.get('registered') === 'true') {
        mostrarAlerta('login-alert', 'Registro exitoso. Ya puedes iniciar sesión.', 'success');
    }

    /* Mostrar / ocultar contraseña. */
    document.querySelectorAll('[data-toggle-password]').forEach(function(boton) {
        boton.addEventListener('click', function() {
            const input = document.getElementById(boton.dataset.togglePassword);
            if (!input) {
                return;
            }
            const oculta = input.type === 'password';
            input.type = oculta ? 'text' : 'password';
            boton.setAttribute('aria-label', oculta ? 'Ocultar contraseña' : 'Mostrar contraseña');
        });
    });

    /* Página /login */
    const loginForm = document.getElementById('loginForm');
    if (loginForm) {
        loginForm.addEventListener('submit', async function(e) {
            e.preventDefault();
            ocultarAlerta('login-alert');
            limpiarErrores(loginForm);

            if (!validarLogin()) {
                return;
            }

            const boton = loginForm.querySelector('button[type="submit"]');
            if (boton) {
                boton.disabled = true;
            }

            const result = await Auth.login(valorCampo('login-email'),
                    document.getElementById('login-password').value);
            if (result.success) {
                Auth.redirectBasedOnRole(result.data.rol);
            } else {
                if (boton) {
                    boton.disabled = false;
                }
                mostrarAlerta('login-alert', result.message, 'error');
            }
        });
    }

    /* Página /register */
    const registerForm = document.getElementById('registerForm');
    if (registerForm) {
        registerForm.addEventListener('submit', async function(e) {
            e.preventDefault();
            ocultarAlerta('register-alert');
            limpiarErrores(registerForm);

            if (!validarRegistro()) {
                return;
            }

            const boton = registerForm.querySelector('button[type="submit"]');
            if (boton) {
                boton.disabled = true;
            }

            const correo = valorCampo('reg-email');
            const dni = valorCampo('reg-dni').replace(/\s+/g, '');
            const telefono = valorCampo('reg-telefono').replace(/\s+/g, '');
            const direccion = valorCampo('reg-direccion');

            const userData = {
                username: correo,
                correo: correo,
                password: document.getElementById('reg-password').value,
                nombres: valorCampo('reg-nombres'),
                apellidos: valorCampo('reg-apellidos'),
                dni: dni,
                telefono: telefono || null,
                direccion: direccion || null
            };

            const result = await Auth.register(userData);
            if (result.success) {
                window.location.href = '/login?registered=true';
            } else {
                if (boton) {
                    boton.disabled = false;
                }
                mostrarAlerta('register-alert', result.message, 'error');
            }
        });
    }

    const staffLoginForm = document.getElementById('staffLoginForm');
    if (staffLoginForm) {
        staffLoginForm.addEventListener('submit', async function(e) {
            e.preventDefault();

            // NUEVO: validación visual
            if (!Validator.validateFields(staffFields)) return;

            const email = document.getElementById('staff-email').value;
            const password = document.getElementById('staff-password').value;

            const result = await Auth.login(email, password);
            if (result.success) {
                Auth.redirectBasedOnRole(result.data.rol);
            } else {
                alert(result.message);
            }
        });
    }

    document.querySelectorAll('.cerrar-sesion').forEach(button => {
        button.addEventListener('click', function(e) {
            e.preventDefault();
            Auth.logout();
        });
    });
<<<<<<< HEAD
});
=======
});
>>>>>>> 6582a7a9a168f0ff5c55c940757fb2b6066936a1
