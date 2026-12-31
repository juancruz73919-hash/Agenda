# Agenda

Agenda de uso personal para Android, hecha con Kotlin y Jetpack Compose.

Muestra la semana en una cuadrícula oscura, con las horas a la izquierda y un bloque de color por evento. También se puede ver por día o de a tres días.

- Toca un hueco o el botón **+** para crear un evento, y un evento para editarlo o borrarlo.
- Desliza hacia los lados, o usa las flechas, para cambiar de semana.
- Los eventos se guardan solo en el celular. Todavía no hay recordatorios.

## Requisitos

- Android Studio Rabbit 2 (2026.2.2) o más reciente.
- Un celular con Android 8.0 o superior y un cable USB de datos.

## Instalar en el celular

1. En Android Studio, elige **Get from VCS** y pega `https://github.com/juancruz73919-hash/Agenda.git`.
2. Espera a que termine la sincronización de Gradle. Si pide instalar componentes del SDK, acepta.
3. En el celular, abre **Ajustes > Acerca del teléfono** y toca siete veces **Número de compilación**. En algunas marcas está dentro de **Información de software**.
4. En **Opciones de desarrollador**, activa **Depuración por USB**.
5. Conecta el celular al computador y acepta el permiso que aparece en la pantalla del celular.
6. En Android Studio, elige tu celular en la lista de dispositivos y pulsa **Run**.

La app queda instalada y sigue funcionando al desconectar el cable.

## Compilar y probar desde la terminal

```
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

En Windows usa `gradlew.bat`. El APK queda en `app/build/outputs/apk/debug/`.
