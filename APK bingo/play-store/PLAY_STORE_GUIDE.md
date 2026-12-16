# Guía para publicar y monetizar **Bingo Scanner** en Google Play Store

Tu app ya cuenta con:
- **Logo minimalista** y banner oficial de Google Play.
- **Guardado permanente** de tablas, números cantados, premios ganados y modo de juego.
- **Monetización doble:** anuncios de **Google AdMob** (banner + intersticial) + compra única **"Quitar anuncios" (Google Play Billing)**.
- **3 idiomas integrados automáticamente:** Español, Inglés (EE. UU./global) y Portugués (Brasil/Portugal).
- **Diseño adaptable** para celulares pequeños, celulares grandes, tablets y modo horizontal.

---

## 1. Configurar Google AdMob (Anuncios)
1. Entra a [https://admob.google.com](https://admob.google.com) con tu cuenta de Google y configura tu cuenta bancaria en **Pagos**.
2. Crea la app Android `Bingo Scanner` y crea 2 bloques de anuncios:
   - 1 bloque **Banner**
   - 1 bloque **Intersticial**
3. Reemplaza los 3 IDs en `admob.properties` (en la raíz de este proyecto):
   ```properties
   ADMOB_APP_ID=ca-app-pub-TU_ID_DE_APP~XXXXXXXXXX
   ADMOB_BANNER_ID=ca-app-pub-TU_ID_DE_BANNER/YYYYYYYYYY
   ADMOB_INTERSTITIAL_ID=ca-app-pub-TU_ID_DE_INTERSTICIAL/ZZZZZZZZZZ
   ```
4. Recompila el bundle firmado:
   ```powershell
   $env:JAVA_HOME = 'C:\Users\isma1\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2'
   .\gradlew.bat bundleRelease assembleRelease
   ```

---

## 2. Configurar compra única "Quitar anuncios" en Google Play Console
La app ya busca el producto integrado con ID **`remove_ads`**. Para activarlo en Google Play Console:
1. Primero sube tu primer `.aab` en una prueba interna o cerrada (Play Console exige subir un bundle antes de crear productos).
2. Ve a **Monetizar con Play → Productos → Productos integrados en la app → Crear producto**:
   - **ID del producto:** `remove_ads` *(exactamente así, en minúsculas)*
   - **Nombre:** `Quitar anuncios (PRO)`
   - **Descripción:** `Elimina todos los banners y anuncios a pantalla completa de forma permanente.`
   - **Precio sugerido:** **\$1.99 USD** o **\$2.99 USD** (Google convierte automáticamente a la moneda local de cada país).
3. Haz clic en **Guardar** y luego en **Activar**. ¡Listo! El botón *"Sin anuncios"* de tu app mostrará automáticamente el precio local y permitirá comprar y restaurar compras.

---

## 3. Archivos listos en este proyecto
- **App Bundle firmado (para Google Play):** `app/build/outputs/bundle/release/app-release.aab`
- **APK Release firmado (para pruebas en celular/tablet):** `app/build/outputs/apk/release/app-release.apk`
- **Ícono 512 × 512 px:** `play-store/ic_playstore_512.png`
- **Banner 1024 × 500 px:** `play-store/feature_graphic_1024x500.png`
- **Política de privacidad HTML:** `play-store/privacy-policy.html` (súbela a GitHub Pages para obtener tu URL HTTPS)
- **Llave de firma (¡HAZ RESPALDO!):** `bingo-release.jks` y `keystore.properties`

---

## 4. Textos multi-idioma listos para la ficha de Google Play

### Español (`es-419` / `es-ES`)
- **Título:** `Bingo Scanner`
- **Descripción breve:** `Escanea tus tablas de Bingo con la cámara y rastrea 5 primeros, Quina y Bingo.`
- **Descripción completa:**
  ```text
  Bingo Scanner es tu asistente inteligente para partidas de Bingo de 75 y 90 bolas en celular y tablet. Olvídate de perder números cuando juegas con varias tablas a la vez.

  CARACTERÍSTICAS PRINCIPALES:
  • Escáner OCR con cámara: apunta a tu tabla física (o carga una foto de galería) para reconocer los 24 números automáticamente. Incluye lectura en vivo, linterna y enfoque táctil.
  • Guardado permanente: tus tablas y el progreso de la partida se guardan automáticamente en tu dispositivo.
  • Seguimiento de múltiples tablas: alterna entre vista grande y vista en cuadrícula para controlar varias tablas al mismo tiempo.
  • Alertas inteligentes de premios: avisos automáticos para 5 primeros números (sin contar el centro libre), Quina (horizontal, vertical o diagonal), Doble Quina, 4 Esquinas y Tabla Llena.
  • Control de premios ya ganados: marca con un toque los premios que otros jugadores ya ganaron para silenciar esas alertas.
  • Opción Sin Anuncios (PRO): compra única opcional para eliminar toda la publicidad para siempre.
  ```

### English (`en-US`)
- **Title:** `Bingo Scanner`
- **Short description:** `Scan your Bingo cards with the camera and track First 5, Lines & Full Card.`
- **Full description:**
  ```text
  Bingo Scanner is your smart companion for 75-ball and 90-ball Bingo games on phones and tablets. Never miss a called number again when playing multiple cards at once!

  KEY FEATURES:
  • Camera OCR Card Scanner: point your camera at any physical Bingo card (or pick a photo from your gallery) to recognize all 24 numbers automatically, with live scan feedback, flashlight, and tap-to-focus.
  • Auto-Saved Cards & Progress: your cards and ongoing game stay saved automatically on your device.
  • Multi-Card Tracking: switch between Large View and Grid View to monitor multiple Bingo cards simultaneously.
  • Smart Win Alerts: instant alerts for First 5 Numbers (excluding the FREE center), Line (horizontal, vertical, or diagonal), Double Line, 4 Corners, and Full Card (Bingo).
  • Claimed Prizes Tracker: tap any prize already won by other players to mute alerts for that prize.
  • Optional Remove Ads (PRO): one-time upgrade to enjoy a completely ad-free experience forever.
  ```

### Português (`pt-BR`)
- **Título:** `Bingo Scanner`
- **Descrição curta:** `Escaneie cartelas de Bingo com a câmera e acompanhe 5 primeiros, Quina e Bingo.`
- **Descrição completa:**
  ```text
  Bingo Scanner é o seu assistente inteligente para partidas de Bingo de 75 e 90 bolas em celulares e tablets. Nunca mais perca um número jogando com várias cartelas ao mesmo tempo!

  PRINCIPAIS RECURSOS:
  • Scanner OCR pela câmera: aponte para sua cartela física (ou escolha uma foto da galeria) para reconhecer os 24 números automaticamente, com leitura ao vivo, lanterna e foco por toque.
  • Salvamento automático: suas cartelas e o andamento da partida ficam salvos no dispositivo.
  • Várias cartelas ao mesmo tempo: alterne entre Visão Grande e Visão em Grade para acompanhar todas as cartelas facilmente.
  • Alertas automáticos de prêmios: avisos para 5 Primeiros (sem contar o centro livre), Quina (horizontal, vertical ou diagonal), Quina Dupla, 4 Cantos e Cartela Cheia.
  • Controle de prêmios já ganhos: marque com um toque os prêmios já vencidos por outros jogadores para silenciar esses alertas.
  • Opção Sem Anúncios (PRO): compra única opcional para remover toda a publicidade para sempre.
  ```

---

## 5. Respuestas obligatorias en Play Console
- **Política de privacidad:** URL pública HTTPS de `privacy-policy.html`.
- **Anuncios:** **Sí, mi app contiene anuncios**.
- **Compras integradas:** **Sí** (`remove_ads`).
- **ID de publicidad (Advertising ID):** **Sí** (Publicidad/marketing y Análisis/prevención de fraudes).
- **Seguridad de los datos (Data Safety):** **Sí** (por el SDK de Google AdMob: IDs de dispositivo, ubicación aproximada, interacciones/diagnósticos, encriptados en tránsito).
- **Público objetivo:** **Mayores de 13 años** (o 18+).
- **Nota para cuentas personales nuevas:** Requiere una **prueba cerrada** con 12 testers durante 14 días continuos antes de pasar a Producción.
