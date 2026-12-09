# SKY RADAR RUSSIA

Native Android app for official, region-level civilian safety warnings in a dark amber interface.

- Regional overview and official notice feed.
- Clear unavailable-data state. The app does not invent alerts or infer that a region is safe when data is missing.
- No precise device location.
- No object coordinates, routes, altitudes, speeds, or predicted movement.

The map is an abstract regional schematic, not a live operational map.

## Build
Requires JDK 17 and Gradle 8.9.

```bash
gradle --no-daemon assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds on every push to `main` and by manual workflow dispatch. The installable debug APK is published as the workflow artifact `SKY-RADAR-RUSSIA-debug-apk`.

## Optional Supabase connection
The app is connected to the existing Supabase project using its public publishable key. The Android app reads only `public.civilian_alerts`; RLS allows read-only access to official, unexpired notices. The key is designed for public client apps and is not a secret.

Only the public anon key may be used in a client app. Never place a Supabase `service_role` key in the APK or repository. The database table is currently empty. Until an authorized operator inserts verified official notices, the app displays **Нет свежих данных**. No live government feed has been connected yet.
