# Signing a release

The Android release build is signed when `keystore.properties` exists in the repository root. Keep that file private;
it is excluded by `.gitignore`. Keep the keystore outside the repository at
`~/Documents/vscode/keystores/circolo40/circolo-release.keystore` so it is not included in commits or build archives.

The properties file has these entries:

```properties
storeFile=../keystores/circolo40/circolo-release.keystore
storePassword=...
keyAlias=circolo-release
keyPassword=...
```

`storeFile` is resolved relative to the repository root. With that local configuration and keystore in place, build a
signed APK and Android App Bundle with:

```sh
./gradlew :app:assembleRelease :app:bundleRelease
```

The signed artifacts are written under `app/build/outputs/apk/release/` and `app/build/outputs/bundle/release/`.
