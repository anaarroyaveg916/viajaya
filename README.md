# ViajaYa

Aplicación para la gestión de vuelos y reservas, desarrollada con Java, Spring Boot y MySQL.

Este proyecto permite ejecutar la aplicación y su base de datos mediante Docker Compose, evitando la necesidad de instalar Java, Maven o MySQL en el equipo local.

## 1. Tecnologías utilizadas

- Java 25.
- Spring Boot.
- Maven.
- MySQL 8.0.
- Docker.
- Docker Compose.

## 2. Requisitos previos

Para ejecutar el proyecto se requiere:

- Git.
- Docker Desktop instalado y en ejecución.
- Docker Compose V2.

No es necesario instalar Java, Maven ni MySQL localmente.

## 3. Estructura del repositorio

```text
viajaya/
├── database/
│   ├── pvy18_autenticacion.sql
│   ├── pvy20_iniciar_reserva.sql
│   └── viajaya_completo.sql
├── viajaya/
│   ├── src/
│   ├── .dockerignore
│   ├── .env.example
│   ├── .gitignore
│   ├── Dockerfile
│   ├── docker-compose.yml
│   └── pom.xml
└── README.md
```

## 4. Clonar el repositorio

```bash
git clone https://github.com/ldperezh27/viajaya.git
cd viajaya
```

## 5. Configurar las variables de entorno

Ingresar a la carpeta de la aplicación:

```bash
cd viajaya
```

Crear el archivo `.env` a partir de la plantilla.

**Windows PowerShell:**

```powershell
Copy-Item .env.example .env
```

**Linux o macOS:**

```bash
cp .env.example .env
```

Revisar el archivo `.env` y configurar una contraseña propia para MySQL.

El archivo contiene las siguientes variables:

| Variable | Valor predeterminado | Descripción |
|---|---|---|
| DB_NAME | viajaya | Nombre de la base de datos |
| DB_ROOT_PASSWORD | Definida localmente | Contraseña de MySQL |
| DB_PORT | 3307 | Puerto MySQL en el equipo anfitrión |
| API_PORT | 8080 | Puerto de acceso a la API |
| MAIL_HOST | host.docker.internal | Servidor de correo |
| MAIL_PORT | 1025 | Puerto del servidor de correo |

Las demás variables de correo permiten configurar usuario, contraseña, autenticación, STARTTLS y remitente.

**Importante:** el archivo `.env` contiene configuración local y credenciales. No debe compartirse ni subirse al repositorio. Para el equipo se debe publicar únicamente `.env.example`.

## 6. Ejecutar el proyecto con Docker Compose

Desde la carpeta `viajaya`, ejecutar:

```bash
docker compose up -d --build
```

Docker Compose realizará las siguientes operaciones:

1. Construirá la imagen de la aplicación utilizando el Dockerfile.
2. Descargará la imagen de MySQL 8.0 si es necesario.
3. Creará la red de comunicación entre los contenedores.
4. Creará el volumen persistente de MySQL.
5. Inicializará la base de datos utilizando `database/viajaya_completo.sql`, cuando el volumen esté vacío.
6. Esperará a que MySQL alcance el estado saludable antes de iniciar la API.

## 7. Acceso a la API

Una vez iniciados los servicios:

- API: http://localhost:8080/api
- Consulta de vuelos: http://localhost:8080/api/vuelos

La conexión entre la API y MySQL se realiza internamente mediante el servicio `mysql`, en el puerto 3306.

Desde el equipo anfitrión, MySQL queda expuesto en el puerto configurado en `DB_PORT`.

## 8. Verificar los servicios

Consultar el estado de los contenedores:

```bash
docker compose ps
```

Los servicios esperados son:

- `api`: aplicación Spring Boot en ejecución.
- `mysql`: base de datos MySQL con estado `healthy`.

Consultar los registros de la API:

```bash
docker compose logs -f api
```

Consultar los registros de MySQL:

```bash
docker compose logs -f mysql
```

## 9. Detener y reiniciar los servicios

Para detener los contenedores:

```bash
docker compose down
```

Este comando elimina los contenedores y la red del proyecto, pero conserva el volumen de MySQL y sus datos.

Para iniciar nuevamente los servicios:

```bash
docker compose up -d
```

**Advertencia:** no utilizar `docker compose down -v` si se desea conservar la información almacenada en MySQL, porque elimina los volúmenes asociados.

## 10. Consideraciones importantes

- Docker Desktop debe permanecer en ejecución mientras se utilice la aplicación.
- El script `viajaya_completo.sql` se ejecuta automáticamente cuando MySQL inicializa un volumen vacío.
- Si el volumen ya contiene datos, el script de inicialización no se ejecuta nuevamente de forma automática.
- Los cambios en las variables de entorno deben revisarse antes de reiniciar los servicios.
- El servicio de correo no está incluido como contenedor en este Docker Compose. La configuración predeterminada supone que Mailpit está disponible en el equipo anfitrión.
- No eliminar el volumen de MySQL si se desea conservar la información de la base de datos.
