# Nerd Launcher (Custom Fork)

Un launcher minimalista y ultraligero para **Android TV / Google TV** con estética de panel de instrumentos / terminal: tipografía monoespaciada **JetBrains Mono Nerd Font**, sin imágenes pesadas, **cero dependencias externas**, **cero permisos de red/internet** y un APK final de ~124 KB.

![Nerd Launcher Home](screenshots/home.png)

**[Descargar nerdlauncher-0.9-universal.apk](https://github.com/RomanSnw/NerdLauncher/raw/main/dist/nerdlauncher-0.9-universal.apk)** · `com.akhilmulpuri.nerdlauncher.custom` · 124 KB · [SHA256SUMS](dist/SHA256SUMS)

> **Créditos y proyecto original:**
> Este proyecto es un fork independiente de **Nerd Launcher**, creado originalmente por **Akhil Mulpuri** dentro del repositorio [`akhilmulpurii/tvlaunchers`](https://github.com/akhilmulpurii/tvlaunchers).
> Se conserva el historial de commits original del autor y su paquete base `com.akhilmulpuri.nerdlauncher` (con `applicationId` `.custom` para poder coexistir sin conflictos).

---

## Capturas

| Menú contextual por app | Ajustes en vivo del launcher |
| :---: | :---: |
| ![Menú contextual](screenshots/menu.png) | ![Ajustes del launcher](screenshots/settings.png) |

| Tema Matrix Green | Gestor de procesos y RAM |
| :---: | :---: |
| ![Tema Matrix Green](screenshots/theme-matrix.png) | ![Gestor de procesos](screenshots/processes.png) |

| Mostrar / Ocultar elementos (19 opciones) |
| :---: |
| ![Mostrar u ocultar elementos](screenshots/elements.png) |

---

## Características principales (v0.9)

### Ultra-ligero por diseño
- **Renderizado en un solo `Canvas`:** [AppsGridView.java](app/src/main/java/com/akhilmulpuri/nerdlauncher/AppsGridView.java) dibuja todo el dock y la cuadrícula de apps en una sola `View` (sin crear `View`/`Drawable`/`Animator` por app), manteniendo el uso de RAM al mínimo.
- **Sin dependencias externas ni servicios en segundo plano:** SDK puro de Android (`minSdk 26`, `targetSdk 34`), sin *polling* continuo; solo se actualiza por eventos del sistema (minuto, cambios de red/paquetes o al volver a Home).
- **Escaneo asíncrono de apps:** la consulta de paquetes y muestreo de colores corre en un único hilo secundario para evitar bloqueos en TV Boxes de pocos recursos.
- **Diálogos bajo demanda:** los menús y ventanas se crean al abrirse y se liberan inmediatamente al cerrarse.

### Dashboard y telemetría
- **Cabecera:** fecha, selector de **Entradas HDMI/AV** (solo si el TV las expone), gestor de **Procesos**, estado de **Red** (Ethernet / Wi-Fi con SSID e intensidad de señal `%`), **Ajustes** (del launcher y de Android TV) y menú de **Energía**.
- **Lecturas en vivo:** badge de tiempo activo (`uptime`), reloj grande (12h / 24h / sistema), semana y día del año, tabla de estadísticas de la app enfocada (último uso, aperturas en 7 días, versión de Android y etiqueta `[APK]` para apps sideloaded).
- **Barra de sistema:** RAM libre (con feedback en tiempo real al cerrar procesos), espacio disponible, **IP local (IPv4)** opcional (ideal para ADB / Plex / Jellyfin) y contador de apps.

### Gestión y personalización de apps
- **Apps nativas de TV + Sideloaded (APK móvil):** muestra tanto apps `LEANBACK_LAUNCHER` como apps `LAUNCHER` instaladas manualmente (con opción para activar/ocultar en ajustes).
- **Menú contextual inteligente** (mantener `OK` o tecla `Menu`/`Info`):
  - **Fijar / Quitar del Dock** en un solo clic.
  - **Mover** libremente con flechas (con pulso visual y guardado automático).
  - **Nombre / Color:** asignar un alias personalizado y elegir color de acento (Automático o paleta curada de 12 colores).
  - **Cerrar app** (segundo plano) y **Forzar cierre** (acceso directo a Info de la app).
  - **Ocultar app** y restaurar desde **Mostrar apps** (selección múltiple).
  - **Desinstalar** (solo apps instaladas por el usuario).
- **Soporte para control remoto (D-pad), ratón / Air Mouse y rueda de scroll.**

### Ajustes en vivo desde el propio TV
Desde **Ajustes -> Ajustes del launcher** (sin recompilar):
- **5 temas:** *Nerd Amber*, *OLED Puro (`#000000`)*, *Matrix Green*, *Gruvbox* y *Catppuccin*.
- **Columnas configurables:** `3`, `4`, `5` o `6` columnas (define también el tamaño del Dock).
- **Orden de apps:** *Manual*, *A-Z*, *Más usadas (7D)* o *Recientes*.
- **Apps Sideloaded:** mostrar u ocultar apps no-Leanback.
- **Formato de reloj:** *Sistema*, *24 horas* o *12 horas*.
- **Mostrar / Ocultar elementos (19 elementos en vivo):** oculta o muestra individualmente cualquier pieza de la interfaz (fecha en cabecera, entradas HDMI, botón Procesos, red/Wi-Fi, señal `%`, botón Apagar, insignia de tiempo activo, reloj grande, fecha/semana, tabla de estadísticas, barra de sistema completa o cada dato por separado — RAM, Espacio, IP local, Apps —, líneas divisoras, etiqueta `[APK]` y elementos del protector de pantalla) con botón **Mostrar todo**. El botón **Ajustes** siempre queda accesible.
- **Protector de pantalla (`NerdDream`):** modo fondo **OLED negro puro (`#000000`)** y **modo nocturno tenue**, con desplazamiento anti burn-in cada minuto.
- **Multi-idioma automático:** Español (`values-es`) e Inglés (`values`) según el idioma del dispositivo.

### Procesos y Energía sin root
- **Gestor de procesos (`PROCESOS`):** muestra RAM libre/total, permite purgar procesos en segundo plano en un clic o cerrar apps individuales (un segundo `OK` abre la pantalla de Info para forzar detención).
- **Menú de energía (`APAGAR`):** servicio de accesibilidad de cero eventos ([NerdPowerService.java](app/src/main/java/com/akhilmulpuri/nerdlauncher/NerdPowerService.java)) para suspender el TV Box o abrir el diálogo nativo de Apagar/Reiniciar sin root.

---

## Compilación e instalación

Requisitos: **JDK 17** y **Android SDK Platform 34**.

```bash
# Compilar APK debug y release
./gradlew assembleDebug assembleRelease

# Instalar vía ADB
adb install -r app/build/outputs/apk/release/app-release.apk
```

### Permisos opcionales vía ADB

```bash
# Mostrar el nombre (SSID) de la red Wi-Fi en la cabecera
adb shell pm grant com.akhilmulpuri.nerdlauncher.custom android.permission.ACCESS_FINE_LOCATION

# Establecer como launcher predeterminado (Google TV / Android TV)
adb shell cmd package set-home-activity --user 0 com.akhilmulpuri.nerdlauncher.custom/com.akhilmulpuri.nerdlauncher.MainActivity

# Establecer el protector de pantalla
adb shell settings put secure screensaver_components com.akhilmulpuri.nerdlauncher.custom/com.akhilmulpuri.nerdlauncher.NerdDream
```

Para el menú **Apagar / Suspender**, activa **"Energía Nerd" / "Nerd Power"** en *Ajustes de Android -> Accesibilidad*.

---

## Colores de apps y arte

- `AppColors.java` incluye colores de marca optimizados para fondo oscuro de apps populares (YouTube, SmartTube, Netflix, Prime Video, Disney+, Stremio, Plex, Jellyfin, Kodi, VLC, Spotify, etc.). Para cualquier otra app, muestrea una sola vez su banner/icono (render 12×12) y limpia entradas obsoletas al actualizarse la app.
- Banner e icono generados desde la fuente: `python3 tools/make-art.py <font.ttf> <out dir>`.

---

## Licencias y derechos

- **Código base original:** © Akhil Mulpuri ([`akhilmulpurii/tvlaunchers`](https://github.com/akhilmulpurii/tvlaunchers)). El repositorio original no incluye un archivo `LICENSE` en la raíz, por lo que este fork mantiene la atribución original y el historial de commits sin aplicar una licencia incompatible sobre el código original.
- **Tipografía:** JetBrains Mono Nerd Font (Regular & Bold), distribuida bajo **SIL Open Font License 1.1** — ver [FONT-LICENSE-OFL.txt](FONT-LICENSE-OFL.txt).
