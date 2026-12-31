# Natural Disasters Realistic (Minecraft Forge 1.20.1)

Mod completo de desastres naturales realistas para **Minecraft Java Edition 1.20.1** con **Forge 47.2.20** y **Java 17**, diseñado para un jugador y servidores multijugador.

## Desastres Incluidos (8 fenómenos integrados en un solo mod)

1. **Tornado (`tornado`, EF0–EF5)**: Embudo giratorio con partículas de polvo/escombros, trayectoria dinámica con cambios de dirección, succión física de entidades y objetos, levantamiento de bloques como `FallingBlockEntity` y destrucción progresiva.
2. **Tsunami (`tsunami`, Nivel 1–5)**: Detecta automáticamente cuerpos de agua cercanos, forma una gran ola que avanza hacia tierra firme, inunda terreno, arrastra entidades/objetos, genera espuma y pierde energía en terreno elevado.
3. **Erupción Volcánica (`volcano`, Nivel 1–5)**: Cráter con lava y magma, columna de ceniza y humo, explosiones periódicas con vibración de cámara, bombas volcánicas balísticas (`FallingBlockEntity` + proyectiles de fuego), flujos de lava expansivos, caída de ceniza y daño térmico.
4. **Terremoto (`earthquake`, Magnitud 3.0–9.5)**: Ondas sísmicas con sacudida de cámara proporcional a magnitud y distancia, vibraciones en entidades, líneas de falla con grietas superficiales y colapso parcial de estructuras/voladizos vulnerables.
5. **Huracán (`hurricane`, Categoría 1–5)**: Sistema ciclónico móvil con ojo más calmado, vientos rotatorios intensos en la pared del ojo, lluvias torrenciales, rayos en bandas exteriores, inundaciones locales y daño a vegetación/estructuras expuestas.
6. **Tormenta Eléctrica Extrema (`thunderstorm`, Nivel 1–5)**: Descargas frecuentes orientadas a puntos elevados, chispas estáticas de advertencia previa, truenos ambientales, lluvia intensa y posibilidad de incendios por rayos.
7. **Ventisca (`blizzard`, Nivel 1–5)**: Vientos helados direccionales, niebla blanca densa de visibilidad reducida, acumulación progresiva de capas de nieve (1 a 8), congelación de agua a hielo y congelación/ralentización a entidades sin refugio ni calor cercano.
8. **Incendio Forestal (`wildfire`, Nivel 1–5)**: Frente de fuego activo impulsado por el viento entre árboles, hojas y vegetación, con humo, brasas, daño térmico/humo y extinción natural con lluvia o durante la fase de disipación.

## Sistema de Realismo y Optimización

- **Tres etapas automáticas**: Formación (0–20%), Intensificación (20–78%) y Disipación (78–100%).
- **Cola de destrucción controlada (`BlockDestructionQueue`)**: Limita estrictamente el máximo de bloques alterados por tick (`maxBlocksPerTick`, por defecto 64) para proteger los TPS del servidor.
- **Protección inteligente**: Protege bloques indestructibles, lista configurable de bloques inmunes y opcionalmente bloques con inventario/BlockEntity, camas y portales (`protectStructures`).
- **Sincronización multijugador**: Lógica física en el servidor (`ServerLevel` + persistencia `SavedData`) y partículas/niebla/cámara/sonidos/HUD en el cliente vía `SimpleChannel`.

## Comandos Disponibles (`/disaster`)

### Activación de desastres (requiere permisos nivel 2 / OP)
- `/disaster tornado <EF0-EF5 | 0-5>`
- `/disaster tsunami <1-5>`
- `/disaster volcano <1-5>`
- `/disaster earthquake <3.0-9.5>`
- `/disaster hurricane <1-5>`
- `/disaster thunderstorm <1-5>`
- `/disaster blizzard <1-5>`
- `/disaster wildfire <1-5>`
- `/disaster random` — Activa un desastre aleatorio habilitado.

### Control y consulta
- `/disaster stop` — Detiene todos los desastres activos.
- `/disaster stop <tipo>` — Detiene un tipo específico de desastre.
- `/disaster clear` — Detiene desastres, limpia agua/fuego rastreado, vacía la cola de bloques y restaura el clima.
- `/disaster radius <12-160>` — Cambia el radio de afectación para desastres activos y futuros.
- `/disaster duration <20-1200>` — Cambia la duración en segundos para desastres activos y futuros.
- `/disaster list` — Lista los 8 desastres y su estado.
- `/disaster info <tipo>` — Muestra detalles y escala de un desastre.
- `/disaster status` — Muestra los desastres activos, fase, tiempo restante y cola de bloques.

## Compilación a archivo `.jar`

### Opción A: Automática con GitHub Actions (sin instalar Java ni Gradle)
1. Descomprime este ZIP y sube el contenido a un repositorio de GitHub (`main` o `master`).
2. Ve a la pestaña **Actions** en GitHub y espera a que finalice el workflow **Build Natural Disasters Mod (Forge 1.20.1)**.
3. Descarga el artefacto `naturaldisasters-realistic-1.20.1-jar` y coloca el `.jar` en `.minecraft/mods/`.

### Opción B: Compilación local
Requisitos: **JDK 17** y **Gradle 8.5** (o abrir el proyecto directamente en IntelliJ IDEA).
```bash
gradle build
```
El archivo compilado y reofuscado listo para Minecraft aparecerá en:
```text
build/libs/naturaldisasters-realistic-1.20.1-1.0.0.jar
```

Para probar directamente en un cliente de desarrollo:
```bash
gradle runClient
```

## Archivos de Configuración

Al iniciar Minecraft con el mod instalado, Forge genera dos archivos en `config/`:
- `naturaldisasters-common.toml`: Activación individual por desastre, intensidades máximas, radio/duración por defecto, límite de desastres simultáneos, distancia máxima de simulación, límite de bloques por tick, destrucción de bloques, daño a entidades, protección de estructuras y listas de bloques protegidos/vulnerables.
- `naturaldisasters-client.toml`: Calidad visual (`LOW`, `MEDIUM`, `HIGH`), multiplicador de partículas, vibración de cámara, efectos atmosféricos/niebla, sonidos ambientales e indicador HUD.
