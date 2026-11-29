# Icona Circolo 40

Il [master PNG](circolo40-squircle.png) è uno squircle con angoli trasparenti e senza contorno. La sagoma è una superellisse di esponente 4, definita da `x⁴ + y⁴ = r⁴`. L’asso di denari e il dorso bordeaux sono un’illustrazione originale generata per il marchio.

## Android

Copia il contenuto di `android/res/` nelle risorse del modulo dell’app. Usa `@mipmap/circolo40_launcher` per `android:icon` nel manifest. Se il manifest dichiara anche `android:roundIcon`, usa lo stesso riferimento. Il PNG include già la sagoma ed è disponibile da `mdpi` a `xxxhdpi`. I launcher che applicano una cornice o una forma propria alle icone possono comunque cambiare la presentazione esterna.

Con AndroidX Core SplashScreen, aggiungi al tema di avvio dell’app questi attributi. Sostituisci `@style/Theme.Circolo40` con il tema effettivo dell’app.

```xml
<style name="Theme.Circolo40.Starting" parent="Theme.SplashScreen">
    <item name="windowSplashScreenBackground">@color/circolo40_splash_background</item>
    <item name="windowSplashScreenAnimatedIcon">@drawable/circolo40_splash</item>
    <item name="postSplashScreenTheme">@style/Theme.Circolo40</item>
</style>
```

Assegna il tema di avvio all’activity launcher nel manifest e chiama `installSplashScreen()` prima di `super.onCreate()`. Il PNG dello splash contiene una tela trasparente da 288 dp. Lo squircle è centrato e rientra nel cerchio di sicurezza da 192 dp.

Riferimenti Android per [icone adattive](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive) e [splash screen](https://developer.android.com/develop/ui/views/launch/splash-screen).
