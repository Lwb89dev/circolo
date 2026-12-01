# Circolo 40 icon

The [master PNG](circolo40-squircle.png) is a squircle with transparent corners and no outline. The shape is a superellipse of exponent 4, defined by `x⁴ + y⁴ = r⁴`. The ace of coins and the burgundy back are an original illustration generated for the brand.

## Android

Copy the content of `android/res/` into the app module's resources. Use `@mipmap/circolo40_launcher` for `android:icon` in the manifest. If the manifest also declares `android:roundIcon`, use the same reference. The PNG already includes the shape and is available from `mdpi` to `xxxhdpi`. Launchers that apply their own frame or shape to icons may still change the outer presentation.

With AndroidX Core SplashScreen, add these attributes to the app's starting theme. Replace `@style/Theme.Circolo40` with the app's actual theme.

```xml
<style name="Theme.Circolo40.Starting" parent="Theme.SplashScreen">
    <item name="windowSplashScreenBackground">@color/circolo40_splash_background</item>
    <item name="windowSplashScreenAnimatedIcon">@drawable/circolo40_splash</item>
    <item name="postSplashScreenTheme">@style/Theme.Circolo40</item>
</style>
```

Assign the starting theme to the launcher activity in the manifest and call `installSplashScreen()` before `super.onCreate()`. The splash PNG holds a 288 dp transparent canvas. The squircle is centred and fits inside the 192 dp safe circle.

Android references for [adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive) and [splash screens](https://developer.android.com/develop/ui/views/launch/splash-screen).
