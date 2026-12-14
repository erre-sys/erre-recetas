# erre-recetas

Microservicio **recetas** de erre: recetas, costeo y producción por tandas (discovery `arquitectura/discovery-recetas.md` del proyecto). Contrato: [`openapi/recipes-api.yaml`](src/main/resources/openapi/recipes-api.yaml). Ruta pública: `/api/v1/recetas`.

## Requisitos
- **Java 25**: el archivo `.java-version` lo fija con jenv.
- **Docker** (Colima): las pruebas y el desarrollo local levantan PostgreSQL con Testcontainers. `colima start --cpu 2 --memory 3 --vm-type vz`.

## Comandos
| Para qué | Comando |
|---|---|
| Compilar, probar y verificar todo | `./mvnw verify` |
| Formatear el código | `./mvnw spotless:apply` |
| Correr el servicio en local (con PostgreSQL en un contenedor) | `./mvnw spring-boot:test-run` |

Nunca se guardan bases de datos, volcados ni archivos `.env` en el repo.

## Arquitectura
Hexagonal, en un solo módulo. `ArchitectureTest` (ArchUnit) hace fallar el build si se rompe:
- `domain`: modelo y reglas. Sin Spring, sin JPA, sin Lombok.
- `application`: casos de uso.
- `infrastructure`: REST, persistencia JPA (único lugar con Lombok), seguridad y configuración.

Contrato primero: el archivo OpenAPI manda, y las pruebas validan cada respuesta contra él. Errores con Problem Details y mensajes en español (`messages.properties`).

## Qué tiene hoy
| Recurso | Para qué | Quién |
|---|---|---|
| `GET /units` | Unidades copiadas de inventario | Todos |
| `GET /ingredients`, `/ingredients/{itemId}` | Insumos copiados de inventario, con sus costos | Todos; los costos, solo ADMIN y CAJERO |
| `GET`/`PUT /cost-settings` | Cómo costea el negocio: costo por minuto, costos indirectos, contingencia, % de costo objetivo, con o sin IVA | Lee ADMIN y CAJERO; cambia ADMIN |
| `GET`/`POST /meal-times`, `PATCH /meal-times/{id}` | "Aplica para": desayuno, almuerzo, cena… | Leen todos; cambia ADMIN |

## Eventos (ADR 0031)
- **Escucha** en la cola `recetas`: `inventory.unit.changed`, `inventory.item.changed` e `inventory.item-cost.changed`, para su **copia** de inventario. Recetas nunca consulta a inventario en línea para costear.
- Cada evento trae el estado completo y reemplaza la copia, **salvo que la copia ya tenga uno más nuevo** (`as_of`): un evento que llega tarde no pisa un dato nuevo.
- La primera vez, la copia se llena con la carga inicial de inventario: `POST /api/v1/inventario/event-replays` (ADMIN).
- Se encienden con `EVENTS_ENABLED=true` y `EVENTS_QUEUE=recetas`. El código común (outbox, aplicación única, DLQ) viene de `erre-template-micro`.

## Flujo de trabajo
Gitflow: ramas `feature/*` → PR con **squash** a `develop`; `release/*` y `hotfix/*` → PR con **merge commit** a `main`. Commits con *Conventional Commits* (`feat:`, `fix:`, `docs:`…). El CI tiene 5 checks obligatorios: `compilar-y-probar`, `secretos`, `dependencias`, `titulo-pr` y `ramas`.

## Licencia
[AGPL-3.0](LICENSE).
