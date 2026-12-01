package com.dayana.viajaya.controllers;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Seguridad básica de la API: rutas que exigen sesión, acceso solo a los datos propios, operaciones
 * de administrador y errores claros sin detalles internos. Laura (usuario 1) y Carlos (usuario 2) son
 * clientes; admin@example.com (usuario 3) tiene rol ADMINISTRADOR en la tabla usuarios. Las operaciones
 * de administrador que se prueban no modifican datos, para no afectar a las demás clases que comparten
 * la base H2.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Seguridad básica de la API")
class SeguridadFuncionalTest {

    private static final String VUELO = """
            {"aerolinea": "Prueba", "origen": "Pasto", "destino": "Ipiales", "fechaSalida": "2028-01-10",
             "horaSalida": "10:00:00", "precio": 100000, "escalas": 0, "cuposDisponibles": 10, "cuposTotales": 10}""";
    private static final String RESERVA = """
            {"fechaReserva": "2026-11-28", "destino": "Prueba", "valor": 1, "estado": "CONFIRMADA", "usuarioId": 2}""";

    @Autowired
    private MockMvcTester mvc;

    private String laura;
    private String admin;

    @BeforeEach
    void iniciarSesiones() throws Exception {
        laura = "Bearer " + iniciarSesion("laura@example.com");
        admin = "Bearer " + iniciarSesion("admin@example.com");
    }

    @Nested
    @DisplayName("Catálogo de vuelos")
    class CatalogoDeVuelos {

        @Test
        @DisplayName("Consultar el catálogo no exige sesión")
        void consultarEsPublico() {
            assertThat(mvc.get().uri("/vuelos/1")).hasStatusOk();
        }

        @Test
        @DisplayName("Crear un vuelo sin sesión responde 401")
        void crearSinSesion() {
            assertThat(mvc.post().uri("/vuelos").contentType(MediaType.APPLICATION_JSON).content(VUELO))
                    .hasStatus(HttpStatus.UNAUTHORIZED);
        }

        @Test
        @DisplayName("Un cliente no puede crear, modificar ni eliminar vuelos")
        void clienteNoAdministraElCatalogo() {
            assertThat(mvc.post().uri("/vuelos").header(HttpHeaders.AUTHORIZATION, laura)
                    .contentType(MediaType.APPLICATION_JSON).content(VUELO))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(mvc.put().uri("/vuelos/1").header(HttpHeaders.AUTHORIZATION, laura)
                    .contentType(MediaType.APPLICATION_JSON).content(VUELO))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(mvc.delete().uri("/vuelos/1").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatus(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("Un administrador sí puede administrar el catálogo")
        void administradorAdministraElCatalogo() {
            assertThat(mvc.delete().uri("/vuelos/999").header(HttpHeaders.AUTHORIZATION, admin))
                    .hasStatus(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("Usuarios")
    class Usuarios {

        @Test
        @DisplayName("Sin sesión no se ve ningún perfil")
        void perfilSinSesion() {
            assertThat(mvc.get().uri("/usuarios/1")).hasStatus(HttpStatus.UNAUTHORIZED);
        }

        @Test
        @DisplayName("Cada usuario ve su propio perfil, sin el hash de la contraseña")
        void vePerfilPropio() {
            MvcTestResult resultado = mvc.get().uri("/usuarios/1").header(HttpHeaders.AUTHORIZATION, laura).exchange();
            assertThat(resultado).hasStatusOk();
            assertThat(resultado).bodyJson().extractingPath("$.correo").isEqualTo("laura@example.com");
            assertThat(resultado).bodyText().doesNotContain("passwordHash");
        }

        @Test
        @DisplayName("El perfil de otro usuario no existe para un cliente")
        void noVePerfilAjeno() {
            assertThat(mvc.get().uri("/usuarios/2").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatus(HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("Un cliente no puede modificar ni eliminar la cuenta de otro")
        void noModificaCuentaAjena() {
            assertThat(mvc.put().uri("/usuarios/2").header(HttpHeaders.AUTHORIZATION, laura)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nombre\": \"X\", \"apellido\": \"X\", \"correo\": \"carlos@example.com\", \"passwordHash\": \"Hackeado123\"}"))
                    .hasStatus(HttpStatus.NOT_FOUND);
            assertThat(mvc.delete().uri("/usuarios/2").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatus(HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("El perfil muestra el rol del usuario")
        void perfilMuestraElRol() {
            assertThat(mvc.get().uri("/usuarios/1").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatusOk()
                    .bodyJson().extractingPath("$.rol").isEqualTo("CLIENTE");
        }

        @Test
        @DisplayName("Nadie se asigna el rol de administrador desde la API")
        void rolNoSeAsignaDesdeLaApi() throws Exception {
            // Registrarse enviando el rol no lo concede.
            assertThat(mvc.post().uri("/usuarios/registro").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nombre\": \"Rol\", \"correo\": \"rol@example.com\", \"password\": \"ViajaYa123\", "
                            + "\"rol\": \"ADMINISTRADOR\"}"))
                    .hasStatus(HttpStatus.CREATED);
            String nuevo = "Bearer " + iniciarSesion("rol@example.com");
            assertThat(mvc.get().uri("/usuarios").header(HttpHeaders.AUTHORIZATION, nuevo))
                    .hasStatus(HttpStatus.FORBIDDEN);

            // Modificar el propio perfil enviando el rol tampoco.
            MvcTestResult perfil = mvc.get().uri("/usuarios/1").header(HttpHeaders.AUTHORIZATION, laura).exchange();
            String json = perfil.getResponse().getContentAsString()
                    .replace("\"rol\":\"CLIENTE\"", "\"rol\":\"ADMINISTRADOR\"");
            assertThat(mvc.put().uri("/usuarios/1").header(HttpHeaders.AUTHORIZATION, laura)
                    .contentType(MediaType.APPLICATION_JSON).content(json))
                    .hasStatusOk()
                    .bodyJson().extractingPath("$.rol").isEqualTo("CLIENTE");
            assertThat(mvc.get().uri("/usuarios").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatus(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("Solo un administrador lista todos los usuarios")
        void listarUsuarios() {
            assertThat(mvc.get().uri("/usuarios").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(mvc.get().uri("/usuarios").header(HttpHeaders.AUTHORIZATION, admin))
                    .hasStatusOk();
        }
    }

    @Nested
    @DisplayName("Reservas")
    class Reservas {

        @Test
        @DisplayName("Un cliente ve sus reservas pero no las de otros")
        void soloSusReservas() {
            assertThat(mvc.get().uri("/reservas/usuario/1").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatusOk();
            assertThat(mvc.get().uri("/reservas/usuario/2").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatus(HttpStatus.NOT_FOUND);
            assertThat(mvc.get().uri("/reservas/3").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatus(HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("Solo un administrador lista todas las reservas")
        void listarReservas() {
            assertThat(mvc.get().uri("/reservas").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(mvc.get().uri("/reservas").header(HttpHeaders.AUTHORIZATION, admin))
                    .hasStatusOk();
        }

        @Test
        @DisplayName("Un cliente no usa el CRUD de reservas")
        void clienteNoUsaElCrud() {
            assertThat(mvc.post().uri("/reservas").header(HttpHeaders.AUTHORIZATION, laura)
                    .contentType(MediaType.APPLICATION_JSON).content(RESERVA))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(mvc.patch().uri("/reservas/3").header(HttpHeaders.AUTHORIZATION, laura)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"estado\": \"CANCELADA\"}"))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(mvc.delete().uri("/reservas/3").header(HttpHeaders.AUTHORIZATION, laura))
                    .hasStatus(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("No se puede iniciar una reserva a nombre de otro usuario")
        void iniciarANombreDeOtro() {
            assertThat(mvc.post().uri("/reservas/iniciar").header(HttpHeaders.AUTHORIZATION, laura)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"vueloId\": 1, \"usuarioId\": 2, \"cantidadPasajeros\": 1, \"pasajeros\": []}"))
                    .hasStatus(HttpStatus.FORBIDDEN);
        }
    }

    @Nested
    @DisplayName("Inicio de sesión")
    class InicioDeSesion {

        @Test
        @DisplayName("Tras 5 intentos fallidos el acceso se bloquea temporalmente (429)")
        void bloqueoPorIntentosFallidos() {
            for (int i = 0; i < 5; i++) {
                assertThat(login("bloqueo@example.com", "Incorrecta1")).hasStatus(HttpStatus.UNAUTHORIZED);
            }
            assertThat(login("bloqueo@example.com", "Incorrecta1"))
                    .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                    .containsHeader(HttpHeaders.RETRY_AFTER);
        }

        @Test
        @DisplayName("Un JSON mal formado responde 400 con un mensaje claro")
        void jsonMalFormado() {
            assertThat(mvc.post().uri("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"correo\": "))
                    .hasStatus(HttpStatus.BAD_REQUEST)
                    .bodyJson().extractingPath("$.error").isNotNull();
        }
    }

    @Nested
    @DisplayName("Errores claros")
    class ErroresClaros {

        @Test
        @DisplayName("La búsqueda indica qué campo debe corregirse")
        void busquedaIndicaElCampo() {
            assertThat(mvc.get().uri("/vuelos/buscar?destino=Medellin&fechaSalida=2027-06-15&pasajeros=1"))
                    .hasStatus(HttpStatus.BAD_REQUEST)
                    .bodyJson().extractingPath("$.error").asString().contains("origen");
            assertThat(mvc.get().uri("/vuelos/buscar?origen=Bogota&destino=Medellin&fechaSalida=2027-06-15&pasajeros=dos"))
                    .hasStatus(HttpStatus.BAD_REQUEST)
                    .bodyJson().extractingPath("$.campo").isEqualTo("pasajeros");
        }

        @Test
        @DisplayName("Un registro con datos más largos de lo permitido responde 400 junto al campo")
        void registroConDatosLargos() {
            MvcTestResult resultado = mvc.post().uri("/usuarios/registro").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nombre\": \"" + "N".repeat(300) + "\", \"correo\": \"largo@example.com\", "
                            + "\"telefono\": \"" + "3".repeat(40) + "\", \"password\": \"A1" + "x".repeat(98) + "\"}")
                    .exchange();
            assertThat(resultado).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(resultado).bodyJson().extractingPath("$.campos.nombre").isNotNull();
            assertThat(resultado).bodyJson().extractingPath("$.campos.telefono").isNotNull();
            assertThat(resultado).bodyJson().extractingPath("$.campos.password").isNotNull();
        }
    }

    private MvcTestResult login(String correo, String clave) {
        return mvc.post().uri("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\": \"" + correo + "\", \"password\": \"" + clave + "\"}")
                .exchange();
    }

    private String iniciarSesion(String correo) throws Exception {
        MvcTestResult resultado = login(correo, "ViajaYa123");
        assertThat(resultado).hasStatusOk();
        return JsonPath.read(resultado.getResponse().getContentAsString(), "$.token");
    }
}
