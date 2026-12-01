package com.example.veterinaria.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.veterinaria.exception.RecursoDuplicadoException;
import com.example.veterinaria.modelo.Usuario;
import com.example.veterinaria.service.UsuarioService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @PostMapping("/registro")
    public ResponseEntity<?> registro(@RequestBody Map<String, String> request) {
        try {
            Usuario datos = new Usuario();
            datos.setUsername(request.get("username"));
            datos.setPassword(request.get("password"));
            datos.setNombres(request.get("nombres"));
            datos.setApellidos(request.get("apellidos"));
            datos.setDni(request.get("dni"));
            datos.setTelefono(request.get("telefono"));
            datos.setCorreo(request.get("correo"));
            datos.setDireccion(request.get("direccion"));

            /* El rol y el estado los decide el servicio, no el cliente. */
            Usuario saved = usuarioService.crearUsuario(datos);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(Map.of("mensaje", "Registro exitoso", "id",
                            saved.getIdUsuario().toString()));
        } catch (RecursoDuplicadoException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("mensaje", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("mensaje", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("mensaje", "No se pudo completar el registro. Inténtalo nuevamente."));
        }
    }

    @PutMapping("/password")
    public ResponseEntity<?> cambiarPassword(Authentication authentication,
            @RequestBody Map<String, String> request) {

        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "No autenticado"));
        }

        try {
            /* El usuario se toma de la sesión, nunca del cuerpo de la petición. */
            usuarioService.cambiarPassword(
                    authentication.getName(),
                    request.get("passwordActual"),
                    request.get("passwordNueva"),
                    request.get("passwordConfirmacion"));

            return ResponseEntity.ok(Map.of("mensaje", "Contraseña actualizada correctamente"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("mensaje", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("mensaje", "Error al actualizar la contraseña"));
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "No autenticado"));
        }

        String username = authentication.getName();
        return usuarioService.findByUsername(username)
                .map(usuario -> {
                    /* Map.of admite como máximo 10 pares, así que se usa LinkedHashMap. */
                    Map<String, Object> datos = new LinkedHashMap<>();
                    datos.put("id", usuario.getIdUsuario());
                    datos.put("username", usuario.getUsername());
                    datos.put("nombres", usuario.getNombres());
                    datos.put("apellidos", usuario.getApellidos());
                    datos.put("correo", valorOrVacio(usuario.getCorreo()));
                    datos.put("telefono", valorOrVacio(usuario.getTelefono()));
                    datos.put("direccion", valorOrVacio(usuario.getDireccion()));
                    datos.put("dni", valorOrVacio(usuario.getDni()));
                    datos.put("especialidad", valorOrVacio(usuario.getEspecialidad()));
                    datos.put("estado", usuario.getEstado());
                    datos.put("rol", usuario.getRol().getNombre());
                    datos.put("fechaActualizacion", usuario.getFechaActualizacion());
                    return ResponseEntity.ok((Object) datos);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    private static String valorOrVacio(String valor) {
        return valor != null ? valor : "";
    }
}
