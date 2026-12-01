# Signing a release

The Android release build is signed when `keystore.properties` exists in the repository root. Keep that file and the
keystore private; both paths are excluded by `.gitignore`.

The properties file has these entries:

```properties
storeFile=circolo-release.keystore
storePassword=...
keyAlias=circolo-release
keyPassword=...
```

Build a signed APK and Android App Bundle with:

```sh
./gradlew :app:assembleRelease :app:bundleRelease
```

The signed artifacts are written under `app/build/outputs/apk/release/` and `app/build/outputs/bundle/release/`.
