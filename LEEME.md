# 🛡️ Guardián WiFi

Descubre quién está conectado a tu WiFi, ponle nombre y dibujo a lo que es tuyo, saca a los intrusos y reinicia el módem. Todo con instrucciones paso a paso.

## 💻 En el computador (Windows, Mac o Linux)

1. Instala **Python 3** desde python.org. En Windows, marca la casilla **"Add Python to PATH"**.
2. Haz doble clic en **`Iniciar Guardian WiFi.bat`** (en Mac o Linux: `iniciar_mac_linux.command`).
3. Se abre el navegador. Toca **¡Buscar intrusos!**

## 📱 Ver el panel desde el celular (usa el escaneo del PC)

1. Abre **`Iniciar Guardian WiFi + celular.bat`**.
2. La ventana negra muestra una dirección (ej. `http://192.168.1.10:8765`) y una **clave de 6 números**.
3. En el celular, conectado al mismo WiFi, abre esa dirección en el navegador y escribe la clave.
   *Si Windows pregunta por el Firewall, elige **Permitir** en "Redes privadas".*

## 🤖 App Android (.apk)

La carpeta `android/` contiene el proyecto completo. Puedes construir el APK de dos formas:

- **Android Studio:** File → Open → carpeta `android` → espera a que sincronice → **Build → Build APK(s)**.
  Encontrarás el APK en `android/app/build/outputs/apk/debug/app-debug.apk`.
- **GitHub, sin instalar nada:** sube la carpeta `android/` a un repositorio. La acción *Construir APK* se ejecuta sola, y el APK aparece en **Actions → (última ejecución) → Artifacts**.

Para instalarlo, pásalo al celular y ábrelo. Android te pedirá permitir "instalar apps desconocidas".

**Límites de Android:** desde Android 10, las apps no pueden ver el código MAC de otros aparatos. La app identifica cada aparato por su **IP** y su nombre. Si el router le cambia la IP, puede volver a aparecer como nuevo.

## ❗ Importante

- **Sacar a un intruso** siempre se hace en el router (Filtro MAC o lista de bloqueados). El Guardián te da el código y te lleva a la página del router.
- La forma más segura es **cambiar la clave del WiFi** (WPA2/WPA3) y **apagar el WPS**.
- **Reiniciar el módem** no saca a un intruso que conoce tu clave.
- Úsalo solo en **tu propia red**.

## 🎨 Diseño

Modo oscuro, letra **Inter** e íconos de línea. Los colores están definidos una sola vez, al inicio del estilo (`:root`).

| Uso | Color |
|---|---|
| Fondo / tarjetas | `#0A0F1C` / `#111A2E` |
| Principal (botones, logo) | Degradado azul `#3B82F6` → cian `#06B6D4` |
| Conocido | Verde `#22C55E` |
| Desconocido | Ámbar `#F59E0B` |
| Bloqueado | Rojo `#F43F5E` |
| Texto | `#E8ECF4` · secundario `#A3AEC4` |

Cada tipo de aparato (celular, TV, consola…) tiene su propio color de ícono para reconocerlo de un vistazo.
