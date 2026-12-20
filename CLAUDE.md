# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Single-module Android app (`:app`, package `com.example.myapplication`), written in Kotlin with XML layouts and ViewBinding. It manages a delivery/sales route: **cargas** (loads/shipments), **clientes**, **pedidos** (orders tied to a carga), **deudas** (debts generated from delivered orders) and **cobros** (payments). The UI text, identifiers and commit messages are in Spanish.

Toolchain: AGP 9 (Kotlin is built in, so no separate Kotlin plugin is applied), compileSdk/targetSdk 36, minSdk 26, Java 11. Dependency versions live in `gradle/libs.versions.toml`, but several libraries (Retrofit, OkHttp logging, Apache POI) are declared inline in `app/build.gradle.kts`.

## Commands

Run these from the repo root. On Windows use `gradlew.bat` or `./gradlew` from Git Bash.

```bash
./gradlew assembleDebug                 # build debug APK
./gradlew installDebug                  # install on connected device/emulator
./gradlew lint                          # Android lint
./gradlew test                          # JVM unit tests (app/src/test)
./gradlew connectedAndroidTest          # instrumented tests (needs device)
./gradlew test --tests "com.example.myapplication.ExampleUnitTest"   # single test class
```

The only tests are the template `ExampleUnitTest` and `ExampleInstrumentedTest`.

## Architecture

**Backend:** all data comes from a remote REST API (a PHP backend, as `api.php` is referenced in comments). `ui/RetrofitClient.kt` holds a singleton `RetrofitClient.api` with `BASE_URL = https://actecnhology.com/api/`, Gson, and BODY-level HTTP logging. Every endpoint is declared in `ui/ApiService.kt`. Most list endpoints wrap their payload in `ApiResponse<T>(success, data)`; some return the raw type (`Cliente`, `PedidoResponse`, `SaldoResponse`, `Void`). Check the existing signature before adding a call. JSON field names map directly onto snake_case Kotlin properties (e.g. `nro_pedido`, `cli_id`, `id_carga`), so models must match the backend's column names.

The backend is the Laravel project `casco-albert/mandio-api`; a local copy lives at `C:\Users\casco\ArchivosProgram\API-REST\mandio-api`. The deployed server can differ from that repo: the app calls `deudas/generar/{id}` and `DELETE deudas/{id}`, which aren't defined there. Debts form a chain per client in the `deuda` table: each row has `saldoAnterior` and a running `totalDeuda`. The client's balance is the latest row's `totalDeuda` minus the cobros recorded against that row. A row with `id_pedido = NULL` is a manual debt (`deudas/manuales`, `deudas/manual`), and only the client's latest debt with no cobros can be deleted.

**Shared helpers:** `MontoFormato` handles amounts in guaraníes (formatting with "." as the thousands separator, a thousands formatter for EditTexts, timestamp → date). `ApiErrores.mensaje(response, …)` extracts Laravel's `message`/`errors` from an error response.

**Network calls** are made directly from Fragments and Adapters with `Call.enqueue(Callback)`. There are no repositories, coroutines or meaningful ViewModels: the `ui/*/…ViewModel.kt` files are leftovers from the Android Studio navigation-drawer template. Follow the existing enqueue pattern unless asked to refactor.

**Legacy SQLite:** `SQLite.kt` is a `SQLiteOpenHelper` from the earlier offline version of the app (see git history: "app con sqlite" → "conectada a api como backend"). It is now only referenced by `DeudaClienteActivity`. New features should go through the API, not SQLite.

**DTO → model mappers:** `DeudaMapper` and `HistorialCobroMapper` convert API DTOs (`DeudaClienteDTO`, `HistorialCobroDTO`) into the UI models used by the adapters.

**Navigation:** there is a single `MainActivity` with a Navigation Component graph (`res/navigation/mobile_navigation.xml`). Destination IDs double as menu item IDs (`btnCliente`, `btnPedido`, `btnCobro`, `btnNuevaCarga`, `btnConfig`, …), so the drawer, the bottom nav and the overflow menu navigate by matching IDs. `MainActivity.onOptionsItemSelected` also routes overflow items manually. Top-level destinations are `nav_inicio`, `btnCliente`, `btnPedido` and `btnCobro`. Alternate layouts exist for `layout-w600dp` and `layout-w1240dp`: the drawer (`nav_view`) and the bottom nav are nullable depending on screen width, and the overflow menu is inflated only when there is no drawer.

Some names don't match what they do, left over from the template:
- `ui/transform/TransformFragment` is the client list screen (`btnCliente`).
- `ClienteFragment` (`btnConfig`) is the "Nuevo Cliente" form.
- `PedidosFragment.kt` defines the class `PedidoFragment` (destination `btnNuevoPedido`). It opens with arguments from the client list (`cli_id`, `id_carga`, `es_edicion`, …) or with none from the menu; with none, it uses the client chosen in the spinner and the latest carga.

**Multi-page PDFs:** every PDF report draws its table through `PdfPaginador`. It repeats the header on each page, numbers the pages, and starts a new page when a row doesn't fit. Call `reservar(alto)` before drawing each row, and call `finalizar()` before `writeTo`.

**Exports:** the `object` helpers `ExportPDF`, `ExportPDFPedidos`, `PDFPedidos`, `ExportCSV` (in `ExportExcel.kt`), `ExportCSVPedidos`, `CSVPedidos` (in `CSVExcel.kt`) and `ExportUtils` generate PDF/CSV/Excel files (Excel through Apache POI). Files are shared through the `FileProvider` configured in `res/xml/file_paths.xml`.

**Network security:** `res/xml/network_security_config.xml` allows cleartext traffic globally and for `192.168.100.6`, a local dev backend. To develop against a local server, change `BASE_URL` in `RetrofitClient`.
