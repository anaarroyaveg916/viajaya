package com.dayana.viajaya.security;

import com.dayana.viajaya.entities.Usuario;
import com.dayana.viajaya.services.IAuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class SessionAuthFilter extends OncePerRequestFilter {

    private final IAuthService authService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        if (!esRutaProtegida(rutaSinContexto(request), request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = extraerToken(request);
        Optional<Usuario> usuarioOpt = authService.validarSesionActiva(token);

        if (usuarioOpt.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"error\":\"Sesión no válida o finalizada. Inicie sesión nuevamente.\"}");
            return;
        }

        request.setAttribute(ControlAcceso.USUARIO_AUTENTICADO, usuarioOpt.get());
        filterChain.doFilter(request, response);
    }

    /**
     * Ruta relativa a la aplicación (sin el context-path /api), para que la protección no dependa
     * de cómo se despliegue la API ni de que la petición llegue con el prefijo.
     */
    private String rutaSinContexto(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contexto = request.getContextPath();
        if (uri == null) {
            return null;
        }
        return contexto != null && !contexto.isEmpty() && uri.startsWith(contexto)
                ? uri.substring(contexto.length())
                : uri;
    }

    private boolean esRutaProtegida(String ruta, String metodo) {
        if (ruta == null) {
            return true;
        }
        // Públicas: login, registro y consulta del catálogo de vuelos.
        if (ruta.equals("/auth/login") || ruta.equals("/usuarios/registro")) {
            return false;
        }
        if (ruta.startsWith("/vuelos")) {
            // Consultar el catálogo es público; crearlo, modificarlo o borrarlo exige sesión.
            return !("GET".equals(metodo) || "HEAD".equals(metodo) || "OPTIONS".equals(metodo));
        }
        return ruta.startsWith("/usuarios") || ruta.startsWith("/reservas");
    }

    private String extraerToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && !authHeader.isBlank()) {
            return authHeader;
        }
        return request.getHeader("X-Session-Token");
    }
}
