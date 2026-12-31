# Agenda

Agenda de uso personal para Android, hecha con Kotlin y Jetpack Compose.

Muestra la semana en una cuadrícula oscura, con las horas a la izquierda y un bloque de color por evento. También se puede ver por día o de a tres días.

- Toca un hueco o el botón **+** para crear un evento, y un evento para editarlo o borrarlo.
- Desliza hacia los lados, o usa las flechas, para cambiar de semana.
- Los datos se guardan solo en el celular. Todavía no hay recordatorios de eventos.

La pestaña **Actividades** es para lo que haces ciertos días sin hora fija, como correr o estudiar:

- El botón de iniciar abre un cronómetro, o una cuenta regresiva con aviso final si la actividad tiene duración. Sigue corriendo aunque cierres la app o reinicies el celular.
- La llama es la racha, y al lado va el cumplimiento del mes. Toca la tarjeta para ver el historial y corregir días pasados.

La pestaña **Finanzas** lleva tus ingresos y gastos:

- El botón **+** registra un movimiento. **Historial** permite buscar, filtrar por fechas, categoría o tipo, y tocar un movimiento para editarlo o borrarlo.
- **Gráficas** muestra el mes elegido y los seis que terminan en él. Toca o arrastra sobre el saldo para leer el de un día.
- En el menú de los tres puntos se cambian las categorías y la moneda (peso colombiano al principio). Cambiar la moneda no convierte lo ya registrado.
- El saldo nunca se guarda: siempre es la suma del historial, así que corregir un movimiento antiguo actualiza todo.

## Cómo se calculan las rachas

Nada de esto se guarda: sale siempre de los registros (`Rachas.kt`), así que corregir un día pasado actualiza todo.

| Día | Racha | Porcentaje |
| --- | --- | --- |
| Tocaba y se hizo (a mano o con una sesión que llega al mínimo) | Suma 1 | Cuenta como hecho |
| No tocaba, aunque se haga | Igual | No cuenta |
| Marcado como descanso | Igual | No cuenta |
| Hoy, mientras falte | Igual | No cuenta |
| Fallo perdonado (uno cada tantos días) | Igual | Cuenta como fallo |
| Fallo | Vuelve a 0 | Cuenta como fallo |

- Una sesión pertenece al día en que empezó, aunque pase de medianoche o cambie la zona horaria.
- Cambiar los días, el mínimo o los fallos perdonados vale desde hoy y no toca el historial.
- Solo hay un temporizador a la vez. Empezar otro guarda antes el que estaba en marcha.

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
