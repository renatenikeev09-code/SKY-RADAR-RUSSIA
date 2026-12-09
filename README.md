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
Review and apply `supabase/schema.sql`, then add repository Actions secrets `SUPABASE_URL` and `SUPABASE_ANON_KEY`. Re-run the workflow after configuring them.

Only the public anon key may be used in a client app. Never place a Supabase `service_role` key in the APK or repository. Without a verified source configured, the app displays **Нет свежих данных**.
