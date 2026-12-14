# DecoTofu

Integrated industrial control, automation, ladder logic, EtherCAT master, and HMI platform built on **Java 21** and **JavaFX**.
**Java 21** と **JavaFX** 上に構築された、WebViewer HMI・ラダーロジックエンジン＆エディタ・SOEM EtherCAT マスタ＆診断コンソール統合プラットフォームです。

---

## Table of Contents / 目次

- [Overview / 概要](#overview--概要)
- [Features / 特徴](#features--特徴)
- [Requirements / 要件](#requirements--要件)
- [Build & Test / ビルドとテスト](#build--test--ビルドとテスト)
- [Run, WebViewer Shell & Persistence / 起動・WebViewer・設定とセキュリティ](#run-webviewer-shell--persistence--起動webviewer設定とセキュリティ)
- [Project Structure / プロジェクト構成](#project-structure--プロジェクト構成)
- [Dependencies / 依存ライブラリ](#dependencies--依存ライブラリ)
- [Plug-ins (`web/plugins/*.jar`) / プラグイン機構](#plug-ins-webpluginsjar--プラグイン機構)
- [Ladder Logic Editor & PLC Engine / ラダーロジックエディタ・PLC エンジン](#ladder-logic-editor--plc-engine--ラダーロジックエディタplc-エンジン)
- [SOEM EtherCAT Monitor (`Ctrl+Shift+M`) / EtherCAT 診断モニタ](#soem-ethercat-monitor-ctrlshiftm--ethercat-診断モニタ)
- [Built-in JavaScript API / 組み込み JavaScript API](#built-in-javascript-api--組み込み-javascript-api)
  - [`window.stage` (`StageSettingsPlugin`)](#windowstage-stagesettingsplugin--main-window--メインウィンドウ制御)
  - [`window.ladders` (`LaddersPlugin`)](#windowladders-laddersplugin--ladder-window-plc-engine-telemetry--safe-actuation--ラダー制御)
  - [`window.soem` (`SoemPlugin`)](#windowsoem-soemplugin--ethercat-master--ethercat-マスタ制御)
  - [`window.dbg` (`Dbg` DevTools)](#windowdbg-dbg-devtools--built-in-devtools--内蔵開発者ツール)
- [Wiki & Examples / Wiki とサンプル](#wiki--examples--wiki-とサンプル)
- [Licenses / ライセンス](#licenses--ライセンス)

---

## Overview / 概要

* **DecoTofu** unifies a JavaFX `WebViewer` HMI runtime, an extensible `web/plugins/*.jar` plug-in loader, a full-featured visual PLC Ladder Logic Editor & cyclic engine (with synchronized Grid and Blueprint Node Graph views), and a native EtherCAT master built on [DecoTofu-SOEM](https://github.com/mizoguch-ken/DecoTofu-SOEM) with a 6-tab professional EtherCAT diagnostic console.
* **DecoTofu** は、JavaFX `WebViewer` HMI ランタイム、拡張可能な `web/plugins/*.jar` プラグイン機構、グリッド表示とブループリントノード図を同期編集できる PLC ラダーエディタ＆周期実行エンジン、および [DecoTofu-SOEM](https://github.com/mizoguch-ken/DecoTofu-SOEM) を用いた EtherCAT マスタ＋6 タブ構成のプロ向け診断コンソールを 1 つに統合したアプリケーションです。

---

## Features / 特徴

* **WebViewer HMI & Secure Origin Isolation**: Renders `web/index.html` (or custom HMIs / trusted URLs), ships Ace Editor (`web/`), embeds a PDFBox-powered PDF viewer (`WebPdfViewerWindow`), manages HTTP/Data/Blob downloads (`WebDownloadManager`), enforces origin trust policies (`WebOriginPolicy`), merges OS TLS certificates by default (`WebSslTrust`), and exposes native/Java APIs safely through dedicated `JsApi` facades.
  * **WebViewer HMI と安全なオリジン分離**: `web/index.html` や独自 HMI を表示し、Ace エディタ（`web/`）、PDFBox ベースの PDF ビューワ（`WebPdfViewerWindow`）、HTTP / Data / Blob ダウンロード管理（`WebDownloadManager`）、オリジン信頼ポリシー（`WebOriginPolicy`）、OS 信頼済み証明書統合（`WebSslTrust`）を備え、専用の `JsApi` ファサード経由で安全に Java/ネイティブ機能を公開します。
* **Extensible Plug-in Architecture (`web/plugins/`)**: Discovers modular plug-in JARs ([WebPlugins](https://github.com/mizoguch-ken/WebPlugins)), shares native-backed libraries cleanly across plug-ins (`SharedPluginLibraries` for `nrjavaserial`), isolates or shares popup state via `WebViewerPlugin.PopupPolicy`, and synchronizes EN/JA locale and Light/Dark theme live.
  * **拡張可能なプラグイン機構 (`web/plugins/`)**: `web/plugins/` の外部 JAR（[WebPlugins](https://github.com/mizoguch-ken/WebPlugins)）を自動読み込みし、`SharedPluginLibraries` によって `nrjavaserial` 等のネイティブ依存ライブラリをプラグイン間で安全に共有します。さらに `PopupPolicy` によるポップアップ分離、言語（EN/JA）・テーマ（Light/Dark）の動的同期に対応しています。
* **Full PLC Ladder Editor & Engine**: Offers dual **Ladder Grid** and **Blueprint Node Graph (`Ctrl+B`)** editing, 153 PLC instructions across 12 categories (including IEC/MELSEC/Omron/AB aliases), static ladder diagnostics (`Ctrl+Shift+D`), unused I/O inspection, address search & replace, step execution (`F10`), JSON persistence, PDF export (`PdfExportOptionsDialog`), visual diff comparison, and cyclic execution linked to WebViewer (`SCR`) and EtherCAT I/O.
  * **高機能 PLC ラダーエディタと周期エンジン**: ラダーグリッド編集と同期する**ブループリントノード表示 (`Ctrl+B`)**、主要 PLC メーカー別名を含む 12 カテゴリ・153 命令、静的チェック（`Ctrl+Shift+D`）、未使用 I/O 検出、アドレス検索・一括置換、ステップ実行（`F10`）、JSON 保存、PDF エクスポート（`PdfExportOptionsDialog`）、差分比較を備え、Web (`SCR`) および EtherCAT I/O と直結して動作します。
* **EtherCAT Master & 6-Tab Diagnostic Console**: Binds `DecoTofu-SOEM` (`decotofusoem.dll` / `.so` / `.dylib`) via `jnr-ffi` for cyclic `LRW`/`LRWDC` process data, redundant NICs, CoE SDO & Complete Access, Distributed Clocks (`dcsync0`/`dcsync01`), `po2so` hooks, and live diagnostics (KPI header, interactive bus topology canvas, byte/LED/typed/named PDO views, searchable `slaveinfo` tree, SDO OD browser & CiA-402 presets, WKC/RX FPS trend chart, ESC `0x0300–0x0313` error counters, ESC `FPRD`/`FPWR` register inspector, and `.txt`/`.json` diagnostic reports).
  * **EtherCAT マスタと 6 タブ統合診断コンソール**: `jnr-ffi` 経由で `DecoTofu-SOEM` をバインドし、周期 PDO、冗長 NIC、CoE SDO（通常 / CA）、DC 同期、`po2so`、および 6 タブ構成の診断ツール（KPI ヘッダ、トポロジ描画、PDO 操作・型デコード、構造化 `slaveinfo`、OD ブラウザ付き SDO 送受信、120 サンプル WKC/FPS トレンド、ESC エラーカウンタ・レジスタ検査、レポート出力）を提供します。

---

## Requirements / 要件

* **Java**: JDK 21 or later including the JavaFX modules (`javafx.web`, `javafx.fxml`, `javafx.swing`, `javafx.controls`, `javafx.graphics`, `javafx.base`, and `jdk.jsobject`).
  * **Java**: JavaFX モジュール（`javafx.web`, `javafx.fxml`, `javafx.swing`, `javafx.controls`, `javafx.graphics`, `javafx.base`）および `jdk.jsobject` を含む JDK 21 以上。
* **Build Tool**: Apache Maven 3.8 or later (enforced in [pom.xml](pom.xml)).
  * **ビルドツール**: Apache Maven 3.8 以上（[pom.xml](pom.xml) の `maven-enforcer-plugin` で検査）。
* **EtherCAT Native Library (Optional / 任意)**: Built from [DecoTofu-SOEM](https://github.com/mizoguch-ken/DecoTofu-SOEM) (`decotofusoem.dll`, `libdecotofusoem.so`, or `libdecotofusoem.dylib`) using CMake 3.28+, MSVC (Windows) or GCC/Clang (Linux/POSIX), and [Npcap](https://npcap.com/) installed in **WinPcap API-compatible Mode** on Windows.
  * **EtherCAT ネイティブライブラリ（任意）**: [DecoTofu-SOEM](https://github.com/mizoguch-ken/DecoTofu-SOEM) をビルドし、Windows では **WinPcap API 互換モードでインストールした Npcap** を用意してください。

---

## Build & Test / ビルドとテスト

### Build Executable JAR / 実行可能 JAR のビルド

```bash
mvn package
```

* Produces the shaded executable JAR with all Maven dependencies at `target/DecoTofu.jar` (alongside the unshaded `target/DecoTofu-2026.09.12.jar`; build outputs are git-ignored).
  * すべての Maven 依存関係を含む実行可能 JAR が `target/DecoTofu.jar` として生成されます（プロジェクトバージョン: `2026.09.12`）。

### Run Unit Tests / ユニットテストの実行

```bash
mvn test
```

* Runs the JUnit 5 test suite on the classpath (`useModulePath=false`).
  * クラスパス上で JUnit 5 ユニットテストを実行します。

---

## Run, WebViewer Shell & Persistence / 起動・WebViewer・設定とセキュリティ

```bash
java -jar target/DecoTofu.jar
```

* **Initial HTML Page (`web/index.html`)**: Loaded automatically on startup. If absent, DecoTofu creates a theme-aware HTML5 landing page (`<title>DecoTofu</title>`) with quick actions (`Open Ladder Editor`, `Version`, `Licenses`, `Theme`, `EN` / `日本語`).
  * **初期 HTML ページ (`web/index.html`)**: 起動時に自動読込されます。存在しない場合はテーマ連動の HTML5 初期画面が自動生成されます。
* **WebViewer Shell & Keyboard Shortcuts**:
  * Navigation: Back (`Alt+Left`), Forward (`Alt+Right`), Smart Reload / Stop (`F5` / `Ctrl+R` / `Esc`), Home (`Alt+Home`), Open Local Page (`Open...`).
  * Launchers & Tools: `Ladders` (`Ctrl+Shift+L`), `SOEM` (`Ctrl+Shift+M`), `Console` (`Ctrl+Shift+C` with unread error counter), `DevTools` (`F12` / `Ctrl+Shift+I`), `Plug-ins`, Find in Page (`Ctrl+F` with `Enter`/`Shift+Enter`/`Esc`), Zoom (`Ctrl+=` / `Ctrl+-` / `Ctrl+0` / `Ctrl+Scroll`, clamped `0.5`–`2.0`), Full Screen (`F11`), Toolbar toggle (`Ctrl+Shift+B`), Status Bar toggle, Light/Dark Theme toggle, Language (`Auto (System)` / `English` / `日本語`).
  * **WebViewer シェルとショートカット**: 戻る (`Alt+Left`)、進む (`Alt+Right`)、再読込/停止 (`F5` / `Ctrl+R` / `Esc`)、ホーム (`Alt+Home`)、ラダー起動 (`Ctrl+Shift+L`)、SOEM モニタ起動 (`Ctrl+Shift+M`)、コンソール表示 (`Ctrl+Shift+C`、未読エラー件数バッジ付き)、開発者ツール (`F12` / `Ctrl+Shift+I`)、プラグイン一覧、ページ内検索 (`Ctrl+F`)、ズーム (`0.5`〜`2.0`、`Ctrl+=`/`-`/`0`/ホイール)、全画面 (`F11`)、ツールバー表示切替 (`Ctrl+Shift+B`)、Light/Dark テーマおよび EN/JA 言語切替を提供します。
* **Built-in PDF Viewer (`WebPdfViewerWindow`)**: Opens PDF documents routed through WebViewer using Apache PDFBox 3.0.8 (`960×720` viewer with page navigation, zoom, text search, and save/download).
  * **内蔵 PDF ビューワ**: PDFBox 3.0.8 により WebViewer 内の PDF を専用ウィンドウで表示（ページ移動・ズーム・検索・保存）できます。
* **Download Manager (`WebDownloadManager` & `WebDownloadBar`)**: Handles HTTP(S) downloads, `data:` URIs (up to `64 MiB` by default), and chunked JS `Blob` transfers (up to `128 MiB` per session, max `4` concurrent blob sessions). Default HTTP download limit is `512 MiB` (configurable via `-Ddecotofu.download.maxBytes` within `1 MiB`–`2 GiB`), with SSRF redirect validation and configurable prompt/auto-save modes (`DOWNLOAD_MODE`: `ASK` / `AUTO`, `DOWNLOAD_DIR` via `Download Settings...`).
  * **ダウンロードマネージャ**: HTTP(S)、`data:` URI（既定上限 `64 MiB`）、および JS `Blob` 分割転送（最大 `4` 並列・`128 MiB`）に対応し、ツールバー下のダウンロードバーで進捗管理できます（HTTP 上限は既定 `512 MiB`、`-Ddecotofu.download.maxBytes` で `1 MiB`〜`2 GiB` の範囲で指定可能、`ASK` / `AUTO` および保存先を「ダウンロード設定」で変更可能）。
* **Origin Trust Policy (`WebOriginPolicy` & `WebTrustedOriginsDialog`)**:
  * **Trusted origins**: Local `file://` pages inside `web/`, plus origins explicitly added in `Trusted Origins...` (`TRUSTED_ORIGINS` in `properties.xml`).
  * **Untrusted origins**: Displays the inline warning banner (`Trust This Origin...` / `Return Home`), appends `— [Untrusted]` / `— [信頼外オリジン]` to the window title, blocks `WebEngine` bridge injection (`SUCCEEDED` is withheld from plug-ins), and triggers fail-closed guards on local-only plug-ins.
  * **オリジン信頼ポリシー**: `web/` 配下のローカル `file://` とユーザーが「信頼するオリジン」へ登録したオリジンのみを信頼済みとみなし、信頼外オリジンでは警告バナー表示・タイトル末尾の識別表記・JS ブリッジ注入の遮断を行います。
* **OS TLS Trust Merging (`WebSslTrust`)**: At startup, DecoTofu merges OS root/CA certificates (Windows `Windows-ROOT`/`Windows-ROOT-LOCALMACHINE`, macOS Keychain, Linux CA bundles) into the default TLS `SSLContext` so WebView HTTPS and plug-ins trust internal/enterprise CAs. Set `-Ddecotofu.ssl.useOsTrustStore=false` (or configure custom `javax.net.ssl.trustStore*`) to opt out.
  * **OS 信頼ストア統合 (`WebSslTrust`)**: 起動時に OS のルート証明書をデフォルト TLS コンテキストへ自動統合します（`-Ddecotofu.ssl.useOsTrustStore=false` またはカスタム `javax.net.ssl.trustStore*` 指定で無効化可能）。
* **Multilingual & Theme Sync**: UI labels, menus, dialogs, ladder instructions, console logs, and compatible plug-ins follow `Auto (System)` / `en` / `ja` (`decotofu.language` property + `WebViewerPlugin.onLanguageChanged`) and `light` / `dark` (`decotofu.theme` property + `WebViewerPlugin.onThemeChanged`).
  * **多言語 (`en` / `ja`) と Light/Dark テーマ同期**: メニュー・ダイアログ・ラダー命令・コンソールログ・対応プラグインが言語とテーマの動的変更に即時追従します。
* **Main Window Persistence (`properties.xml`)**: Stores `STAGE_MAXIMIZED`, `STAGE_WIDTH` (`960.0`), `STAGE_HEIGHT` (`640.0`), `STAGE_X`, `STAGE_Y`, `THEME` (`LIGHT` / `DARK`), `WEB_ZOOM` (`1.0`), `VIEW_TOOLBAR` (`true`), `VIEW_STATUS_BAR` (`true`), `LANGUAGE` (`auto` / `en` / `ja`), `TRUSTED_ORIGINS`, `DOWNLOAD_MODE` (`ASK` / `AUTO`), and `DOWNLOAD_DIR`. Corrupted values are logged and safely defaulted.
  * **メインウィンドウ設定 (`properties.xml`)**: 上記キーを永続化し、破損値はログ出力の上で安全な既定値へフォールバックします。
* **Application Directory Resolution & Console Logs (`PathResolver`, `log/`)**: Uses current directory if `properties.xml` or `web` exists there; otherwise resolves from `DecoTofu.jar` / class location (walking up to `MAX_PARENT_LOOKUP = 3` parents), then `java.class.path`, then `user.dir`. If `<appDir>/log` exists, console output writes to `log/Console_yyyyMMddHHmmss.txt`.
  * **アプリ基準ディレクトリ解決とログ出力**: カレントディレクトリまたは最大 3 階層親までのマーカー（`properties.xml` / `web`）から基準パスを解決し、`<appDir>/log` が存在する場合は `log/Console_yyyyMMddHHmmss.txt` にログを記録します。

---

## Project Structure / プロジェクト構成

| Path / パス | Description / 説明 |
| :--- | :--- |
| `src/main/java/ken/mizoguch/decotofu` | Entry point (`DecoTofu`), `I18n`, `PathResolver`, `ShutdownHook`, `JavaLibrary`<br>アプリ起動エントリ・i18n・パス解決・終了フック・ネイティブ読込 |
| `src/main/java/ken/mizoguch/webviewer` | `WebViewer`, `DesignWebController`, `StageSettingsPlugin` (`stage`), `WebOriginPolicy`, `WebSettingsStore`, `WebPluginManager`, `WebPluginsDialog`, `WebPdfViewerWindow`/`Pane`/`Document`/`Loader`, `WebDownloadManager`/`Bar`/`Support`, `WebSslTrust`, `SharedPluginLibraries`, `WebEditorCompat`<br>WebViewer・ウィンドウ制御・オリジン/ダウンロード/PDF/プラグイン管理 |
| `src/main/java/ken/mizoguch/webviewer/dbg` | `Dbg` (`dbg`, `WebViewerDebugHost`), `DevTools`, `Agent`, `Bridge`, `Journal`, `Archive`, `Licenses`, `Harness`<br>内蔵 7 タブ DevTools・コンソール/通信記録・WebAuto Studio 連携・Firebug Lite |
| `src/main/java/ken/mizoguch/webviewer/plugin` | `WebViewerPlugin`, `WebViewerDebugHost`, `WebAutoDebugBridge`<br>ホスト・プラグイン・デバッガ/WebAuto 連携インターフェース |
| `src/main/java/ken/mizoguch/ladders` | `Ladders`, `DesignLaddersController`, `LadderGridPane`, `LadderBlueprint*` (Node Graph View), `LadderCommandCatalog` (153 instructions), `LadderDiagnostics`, `LadderDiffEngine`, `LadderPdfExporter`, `LadderTelemetry`, `SoemMonitorDialog`/`Formatter`/`TopologyCanvas`/`TrendChartCanvas`, `LaddersPlugin` (`ladders`)<br>ラダーエディタ（グリッド＆ブループリント）・周期エンジン・静的診断・PDF・SOEM モニタ |
| `src/main/java/ken/mizoguch/soem` | JNR-FFI SOEM 2.0 binding (`Soem`, `SoemLibrary`, `SoemEtherCAT*`, `SoemEcatThread`, `SoemEcatCheck`, `SoemSlaveInfo`, `SoemDiagnostics`) and `SoemPlugin` (`soem`)<br>SOEM EtherCAT マスタバインディング・診断モデル・`soem` プラグイン |
| `src/main/java/ken/mizoguch/console` | `Console` & `ConsoleViewerWindow` (`Ctrl+Shift+C`)<br>コンソール出力・ファイル保存・ログビューワ |
| `src/main/java/module-info.java` | Java module descriptor (`module DecoTofu`)<br>Java モジュール定義 |
| `src/main/resources/fxml` | `DesignWeb.fxml`, `DesignLadders.fxml`, `DesignLaddersDifference.fxml`<br>JavaFX FXML レイアウト定義 |
| `src/main/resources/css` | `decotofu-light.css`, `decotofu-dark.css`<br>Light / Dark テーマ用スタイルシート |
| `src/main/resources/dbg`, `firebug-lite` | Built-in DevTools UI (`devtools/`), ES5 page `agent.js`, sample/probe pages, and legacy `firebug-lite` assets<br>内蔵 DevTools UI・ページ監視エージェント・サンプル・Firebug Lite リソース |
| `src/main/resources/ken/mizoguch/decotofu/i18n` | `messages.properties`, `messages_ja.properties`<br>英語・日本語 UI/ログリソースバンドル |
| `src/main/resources/icons`, `font`, `LICENSES` | App icons (`icon_016.png`–`icon_512.png`), PDF fonts (`Myrica`, `MyricaM`), third-party `LICENSES`<br>アプリアイコン・PDF 埋込フォント・ライセンス全文 |
| `src/test/java` | JUnit 5 test suite across `decotofu`, `webviewer`, `ladders`, `soem`, and `console`<br>各パッケージを網羅する JUnit 5 ユニットテスト |
| `web/` & `web/plugins/` | Local HTML root (`index.html`, Ace Editor `1.44.0`) and external plugin JAR directory<br>Web ルート（Ace 1.44.0 同梱）および外部プラグイン配置先 |

---

## Dependencies / 依存ライブラリ

Declared in [pom.xml](pom.xml) (JavaFX modules are resolved from the JDK via `module-info.java`):

```xml
<dependencies>
    <dependency>
        <groupId>io.github.java-diff-utils</groupId>
        <artifactId>java-diff-utils</artifactId>
        <version>4.17</version>
    </dependency>
    <dependency>
        <groupId>com.google.code.gson</groupId>
        <artifactId>gson</artifactId>
        <version>2.14.0</version>
    </dependency>
    <dependency>
        <groupId>com.github.jnr</groupId>
        <artifactId>jnr-ffi</artifactId>
        <version>2.3.3</version>
    </dependency>
    <dependency>
        <groupId>org.apache.pdfbox</groupId>
        <artifactId>pdfbox</artifactId>
        <version>3.0.8</version>
    </dependency>
    <dependency>
        <groupId>org.junit.jupiter</groupId>
        <artifactId>junit-jupiter</artifactId>
        <version>5.14.4</version>
        <scope>test</scope>
    </dependency>
</dependencies>
```

---

## Plug-ins (`web/plugins/*.jar`) / プラグイン機構

* **Discovery & Loading (`WebPluginManager`)**: Loads every JAR in `web/plugins/` whose `META-INF/MANIFEST.MF` `Main-Class` implements `ken.mizoguch.webviewer.plugin.WebViewerPlugin`. Non-matching JARs are skipped cleanly and initialization errors are isolated so one broken JAR does not block remaining plug-ins (`stage.getPlugins()` and the `Plug-ins` dialog report `loaded`, `skipped`, and `failed` entries).
  * **検出と障害分離 (`WebPluginManager`)**: `web/plugins/*.jar` のうち `Main-Class` が `WebViewerPlugin` を実装する JAR を起動時に読み込みます。非対応 JAR はスキップされ、1 つのプラグインの失敗で他が止まることはありません。
* **Shared Native Library ClassLoader (`SharedPluginLibraries`)**: Built-in shared loader caches libraries with JNI native binaries (currently `nrjavaserial`) so plug-ins such as `Serial` and `OnlineArt` resolve the same `SerialPort` classes and can pass live `SerialPort` instances across plug-in boundaries cleanly.
  * **ネイティブライブラリ共有ローダ (`SharedPluginLibraries`)**: JNI バイナリを含む `nrjavaserial` をプラグイン間で共通クラスローダからロードし、`Serial` と `OnlineArt` 間での `SerialPort` インスタンス受け渡しや重複ロード防止を実現しています。
* **JavaScript Binding & `JsApi` Encapsulation**: On `Worker.State.SUCCEEDED` for a **trusted origin**, DecoTofu binds `plugin.jsApi()` to `window.<functionName>` (when `functionName()` is non-blank and `window[name]` is `"undefined"`), and automatically invokes `window.setup()` if defined. Host methods (`initialize`, `state`, `close`, `stage`, etc.) remain hidden behind `jsApi()`.
  * **JS バインドと `JsApi` カプセル化**: **信頼済みオリジン**でのページ読み込み完了時、`window[functionName]` が未定義の場合に `plugin.jsApi()` を登録し、`setup()` が定義されていれば自動実行します。
* **Popup Policy (`WebViewerPlugin.PopupPolicy`)**:
  * `SHARED` (default): Popup `WebViewer` reuses the parent instance without calling `initialize()`, `state()`, or `close()` again.
  * `ISOLATED`: Popup `WebViewer` creates a dedicated instance via `createPopupInstance()`, owns its lifecycle, and closes it when the popup closes.
  * `NONE`: Excluded from popup windows.
* **Official Plug-ins ([WebPlugins](https://github.com/mizoguch-ken/WebPlugins))**:
  * `SHARED`: `CapAiClient.jar` (`capaiclient`), `CapAiServer.jar` (`capaiserver`), `OnlineArt.jar` (`onlineArt`), `Serial.jar` (`serial`), `WebCam.jar` (`webcam`) — `CapAiClient`, `CapAiServer`, and `Serial` support multiple independent instances via `create(id)` / `create()` / `get(id)` / `has(id)` / `list()` / `remove(id)` / `closeAll()`.
  * `ISOLATED`: `Db.jar` (`db`, local-origin gated), `File.jar` (`file`), `Ftp.jar` (`ftp`), `Jasper.jar` (`jasper`, local-origin gated), `Llm.jar` (`llm`), `Printer.jar` (`printer`), `WebAuto.jar` (`webauto`). *(DevTools `Dbg` / `window.dbg` is now built directly into DecoTofu.)*
  * Every official plug-in exposes `<plugin>.licenses()` (and most expose `lastError()` / `status()`).

### Custom Plug-in Example / カスタムプラグイン実装例

```java
package example;

import java.nio.file.Path;
import java.util.List;
import javafx.concurrent.Worker;
import javafx.scene.image.Image;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import ken.mizoguch.webviewer.plugin.WebViewerPlugin;

public class MyPlugin implements WebViewerPlugin {

    private WebViewerPlugin webViewer_;

    public static final class JsApi {
        private final MyPlugin owner_;
        private JsApi(MyPlugin owner) { owner_ = owner; }
        public String hello() { return owner_.hello(); }
    }

    @Override public void initialize(WebViewerPlugin webViewer) { webViewer_ = webViewer; }
    @Override public String functionName() { return "myplugin"; }
    @Override public Object jsApi() { return new JsApi(this); }
    @Override public void state(Worker.State state) {}
    @Override public void close() {}
    @Override public Stage stage() { return webViewer_.stage(); }
    @Override public List<Image> icons() { return webViewer_.icons(); }
    @Override public WebEngine webEngine() { return webViewer_.webEngine(); }
    @Override public Path webPath() { return webViewer_.webPath(); }
    @Override public void writeStackTrace(String n, Throwable t) { webViewer_.writeStackTrace(n, t); }
    @Override public void write(String n, String m, boolean err) { webViewer_.write(n, m, err); }

    public String hello() { return "hello"; }
}
```

* When packaged in `web/plugins/MyPlugin.jar` (or extending `PluginSupport` from `PluginKit` to omit boilerplate delegation), trusted pages can call `myplugin.hello()`.
  * `web/plugins/MyPlugin.jar` に配置する（または `PluginKit` の `PluginSupport` を継承する）ことで、ページ JS から `myplugin.hello()` を呼び出せます。

---

## Ladder Logic Editor & PLC Engine / ラダーロジックエディタ・PLC エンジン

* **Dual Synchronized Views (Grid & Blueprint `Ctrl+B`)**: Edit circuits either in the classic IEC/PLC **Ladder Grid** (`LadderGridPane`, direct inline typing on selected cells, auto-complete addresses, drag/copy/paste/wire shortcuts) or in the **Blueprint Node Graph View** (`LadderBlueprintPane`, `LadderBlueprintEditor`, `LadderBlueprintModel`, `LadderBlueprintLayout`) toggleable via `View > Blueprint View` (`Ctrl+B`).
  * **グリッド ＆ ブループリント同期編集 (`Ctrl+B`)**: 従来のセル形式**ラダーグリッド**に加え、ブロックと配線・分岐をノードグラフとして可視化・編集できる**ブループリントビュー (`Ctrl+B`)** を搭載し、両ビュー間で相互同期します。
* **Menus & Keyboard Shortcuts (`DesignLadders.fxml`)**:
  * `File`: `New` (`Ctrl+N`), `Open...` (`Ctrl+O`), `Open Recent` (`1–10`, `Clear Recent`), `Save` (`Ctrl+S`), `Save As...` (`Ctrl+Shift+S`), `Export as PDF...` (`Ctrl+P` with `PdfExportOptionsDialog`), `Difference...` (`DesignLaddersDifference`), `Close`
  * `Edit`: `Undo` (`Ctrl+Z`), `Redo` (`Ctrl+Y`), `Cut` (`Ctrl+X`), `Copy` (`Ctrl+C`), `Paste` (`Ctrl+V`), `Delete` (`Delete`), `Edit Block...` (`F2` / `Enter`), `Invert Block` (`Ctrl+I`), `Cycle Edge` (`Ctrl+/`), `Wire` (`Left/Right/Up/Down` via `Ctrl+Arrow`), `Insert Row` (`Shift+Insert`), `Delete Row` (`Shift+Delete`), `Insert Column` (`Ctrl+Shift+Insert`), `Delete Column` (`Ctrl+Shift+Delete`), `Find Usages` (`Ctrl+F`), `Find Address...` (`Ctrl+Shift+F`), `Replace Address...` (`Ctrl+H`)
  * `Command`: 12 instruction categories (`Contact` .. `Other`)
  * `Tab`: `New Tab` (`Ctrl+T`), `Duplicate Tab` (`Ctrl+D`), `Close Tab` (`Ctrl+F4`), `Rename Tab...` (`Ctrl+F2`), `Grid Size...`, `Move Tab Left` (`Alt+Left`), `Move Tab Right` (`Alt+Right`), `Previous Tab` (`Ctrl+Shift+Tab`), `Next Tab` (`Ctrl+Tab`)
  * `View`: `Toolbar`, `I/O Panel`, `Status Bar`, `Blueprint View` (`Ctrl+B`), `Zoom In` (`Ctrl+=`), `Zoom Out` (`Ctrl+-`), `Reset Zoom` (`Ctrl+0`), `Expand All I/O`, `Collapse All I/O`, `Clear Find Results`, `Theme` (`Light` / `Dark`), `Language` (`Auto (System)` / `English` / `日本語`), `Console Log...` (`Ctrl+Shift+C`)
  * `Tools`: `Connect` (`F7`), `Run` (`F5`), `Stop` (`Shift+F5`), `Step` (`F10`), `Toggle Block Value` (`F8`), `Reset All I/O` (`Ctrl+Shift+R`), `Reset Cycle Time Stats`, `Check Ladder...` (`Ctrl+Shift+D`), `Unused I/O...`, `SOEM EtherCAT Monitor...` (`Ctrl+Shift+M`), `Ideal Cycle Time...`, `Undo History Limit...`, `Enable Scripts (SCR)`
  * `Help`: `Keyboard Shortcuts...` (`F1`), `Command Reference...`, `Licenses...`, `About...`
* **Static Ladder Diagnostics (`LadderDiagnostics`, `Ctrl+Shift+D`)**: Analyzes all tabs for disconnected blocks, empty operands, unmatched structured flow (`MC`/`MCR`, `FOR`/`NEXT`/`BREAK`, `CALL`/`SBR`/`RET`, `JMP`/`LBL`), duplicate coils, unwritten inputs, and unread outputs.
  * **静的ラダー診断 (`Ctrl+Shift+D`)**: 未接続ブロック、オペランド未指定、制御構造（`MC`/`MCR`・`FOR`/`NEXT`/`BREAK`・`CALL`/`SBR`/`RET`・`JMP`/`LBL`）の不整合、重複コイル、未書き込み入力・未参照出力を自動検出し、ダブルクリックで該当箇所へジャンプできます。

### Supported PLC Instruction Set (153 Instructions across 12 Categories) / 対応 PLC 命令一覧

Defined in `LadderCommandCatalog.java` with vendor alias recognition (`LadderBlock.aliases()` across MELSEC / Omron / IEC 61131-3 / Allen-Bradley mnemonics):

| Category / カテゴリ | Instructions / 命令 | Common Aliases / 主な別名例 |
| :--- | :--- | :--- |
| **1. Contact (14)** | `LD`, `/LD`, `@LD`, `/@LD`, `%LD`, `/%LD`, `INV`, `MEP`, `MEF`, `ON`, `OFF`, `FIRST`, `P01S`, `P1S` | `XIC`, `LDI`/`XIO`/`LDN`, `LDP`/`UP`, `LDF`/`DOWN`, `LDPI`, `LDFI`, `ONS`/`R_TRIG`, `OSF`/`F_TRIG`, `SM400`/`P_ON`, `SM401`/`P_OFF`, `SM402`/`S:FS`, `SM410`, `SM412` |
| **2. Comparison (13)** | `=`, `<>`, `<`, `<=`, `>`, `>=`, `RNG`, `/RNG`, `&`, `\|`, `^`, `BIT`, `/BIT` | `EQ`/`EQU`/`==`, `NE`/`NEQ`/`!=`, `LT`/`LES`, `LE`/`LEQ`, `GT`/`GRT`, `GE`/`GEQ`, `BAND`, `TST` |
| **3. Output (14)** | `OUT`, `/OUT`, `@OUT`, `/@OUT`, `%OUT`, `/%OUT`, `SET`, `RES`, `ALT`, `SR`, `RS`, `BSET`, `BRST`, `BINV` | `OTE`, `OUTN`, `PLS`/`DIFU`/`OSR`, `PLF`/`DIFD`, `OTL`, `RST`/`OTU`, `FF`/`TOG`, `KEEP` |
| **4. Timer / Counter (10)** | `TIM`, `/TIM`, `TOF`, `RTO`, `TP`, `BLINK`, `CNT`, `/CNT`, `CTD`, `CTUD` | `TON`, `TONR`/`STIM`/`TTIM`, `FLK`/`FLICKER`, `CTU` |
| **5. Data & Conversion (19)** | `MOV`, `XCH`, `SEL`, `LIM`, `SCL`, `CMP`, `ZCP`, `BCD`, `BIN`, `GRAY`, `GBIN`, `INT`, `ROUND`, `FLR`, `CEIL`, `DEG`, `RAD`, `TRD`, `SCAN` | `MOVE`, `EXCH`, `LIMIT`/`CLAMP`, `SCALE`, `GRY`, `TRUNC`, `FLOOR`, `DATERD`/`DATE`/`RTC` |
| **6. Block / Array / FIFO / Shift (19)** | `BMOV`, `FMOV`, `ZSET`, `ZRST`, `SUM`, `MEAN`, `AMIN`, `AMAX`, `SORT`, `SER`, `MUX`, `DMUX`, `FIFW`, `FIFR`, `LIFR`, `SFTL`, `SFTR`, `WSFL`, `WSFR` | `XFER`/`COP`, `FLL`/`FILL`, `SETA`, `RSTA`/`ZRES`, `WSUM`, `SRCH`/`FIND`/`FSC`, `SRT`, `FFL`/`PUSH`, `FFU`/`FIFO`, `LFU`/`POP`/`LIFO`, `SFT`/`BSL`, `BSR`, `WSFT` |
| **7. Arithmetic (16)** | `ADD`, `SUB`, `MUL`, `DIV`, `MOD`, `INC`, `DEC`, `MIN`, `MAX`, `ABS`, `NEG`, `SIGN`, `AVE`, `SQR`, `POW`, `RND` | `AVG`, `SQRT`, `EXPT`, `SGN` |
| **8. Advanced Math (12)** | `SIG`, `EXP`, `LN`, `LOG`, `SIN`, `COS`, `TAN`, `ASIN`, `ACOS`, `ATAN`, `ATAN2`, `HYPOT` | — |
| **9. Bitwise (17)** | `AND`, `OR`, `XOR`, `NOT`, `NAND`, `NOR`, `XNOR`, `SFL`, `SFR`, `SLR`, `ROL`, `ROR`, `SWAP`, `BREV`, `BCNT`, `DECO`, `ENCO` | `WAND`, `WOR`, `WXOR`, `CML`/`MVN`, `XNR`, `SHL`/`SL`, `SHR`/`ASR`, `LSR`, `SUMB`/`POPCNT` |
| **10. Process / Analog (5)** | `PID`, `RAMP`, `HYST`, `DEAD`, `LPF` | `DEDB`, `FILT`/`EMA` |
| **11. Program Control (12)** | `MC`, `MCR`, `JMP`, `LBL`, `CALL`, `SBR`, `RET`, `FOR`, `NEXT`, `BREAK`, `END`, `NOP` | `CJ`, `JSR`/`SBS`, `SBN`/`SUBR`, `SRET`, `FEND` |
| **12. Other (2)** | `;` (Block Comment), `SCR` (JavaScript Block) | — |

* **Addressing, Safety & `ladder/properties.xml`**:
  * Addresses without a leading `.` are **global** across tabs (`tabIndex == 0`); addresses starting with `.` are **local** to their tab.
  * When `ladders.isScriptEnable()` is `true` and a file containing `SCR` blocks is opened on the JavaFX Application Thread, DecoTofu prompts before keeping scripts; if disabled, declined, or opened off the FX thread, `SCR` code is **silently stripped**. Maximum `SCR` script length is `4096` characters (`LADDER_IO_SCRIPT_MAX_LENGTH`).
  * Cyclic execution stops automatically after `100` consecutive cycle errors (`LADDER_CYCLE_ERROR_LIMIT`).
  * `ladder/properties.xml` persists: `STAGE_MAXIMIZED`, `STAGE_X`, `STAGE_Y`, `STAGE_WIDTH`, `STAGE_HEIGHT`, `PANE_ROOT_WIDTH`, `PANE_ROOT_HEIGHT`, `SPLIT_DIVIDER_IO_LADDER`, `SPLIT_DIVIDER_IO_IO`, `WORK_FILE_PATH`, `HISTORY_GENERATION`, `IDEAL_CYCLE_TIME`, `LADDER_SCRIPT_ENABLE`, `THEME`, `ZOOM_LEVEL`, `VIEW_TOOLBAR`, `VIEW_IO_PANEL`, `VIEW_STATUS_BAR`, `VIEW_BLUEPRINT`, and `MENU_RECENT_FILE_1`–`MENU_RECENT_FILE_10`.

---

## SOEM EtherCAT Monitor (`Ctrl+Shift+M`) / EtherCAT 診断モニタ

Accessible from both the WebViewer toolbar (`SOEM`) and Ladder Editor (`Tools > SOEM EtherCAT Monitor...` / `Ctrl+Shift+M`), `SoemMonitorDialog` serves as a real-time 6-tab diagnostic console powered by `SoemDiagnostics`:

* **Executive KPI Header & Global Toolbar**: 6 color-coded KPI cards (**WKC / Expected + Drops**, **Slaves (OP) + Master State**, **Cycle Time + DC Time**, **RX Frames/s + Library Status**, **IO Bytes Out/In + E-Bus mA**, **Errors + `docheckstate`**), mode badges (`Overlapped`, `Packed`, `Redundant`, active NIC), configurable auto-refresh (`250 ms`, `500 ms`, `1 s` default, `2 s`), stats reset, and **Export Report** (`.txt` summary or `.json` diagnostic bundle).
  * **KPI ヘッダとグローバル操作**: 6 枚のステータス連動 KPI カード（WKC・スレーブ OP 率・サイクル/DC 時刻・RX フレームレート・IO/E-Bus 電流・エラー/`docheckstate`）、動作モードバッジ、自動更新周期（`250 ms` / `500 ms` / `1 s` / `2 s`）、統計リセット、診断レポート出力（`.txt` / `.json`）を備えます。
* **6 Diagnostic Tabs / 6 つの診断タブ**:
  1. **Connection & Scan / 接続・スキャン**: Load native `decotofusoem` library directly, configure primary/redundant NIC (`ifname2`), IO map size, cycle time, Overlapped / Packed modes, Start/Stop master, run a **Single-NIC Probe** (identifying permission, Npcap, or link issues with actionable hints), or run a cancelable **Scan All Adapters** sweep.
  2. **Slaves & Topology / スレーブ・トポロジ**: Live slave table (state badge, AL Status decode, propagation delay, DC support, parent/ports, lost/error flags), explicit state transitions (`INIT` / `PRE_OP` / `SAFE_OP` / `OPERATIONAL`), Reconfig / Recover / Error Ack, **DC Sync0 / Sync01** configuration modal, Cyclic Mailbox activation, interactive **Graphic Bus Topology Canvas (`SoemTopologyCanvas`)** / **Tree** view toggle, and right-click jump to PDO / Details / SDO / ESC registers.
  3. **Process Data & I/O / プロセスデータ・I/O**: Raw **Tx/Rx PDO byte grid** with change highlighting, interactive **8-bit output LED bit-toggle strip** + Zero All Outputs safety action, live multi-type decoder (`UINT8`, `INT8`, `UINT16`, `INT16`, `UINT32`, `INT32`, `FLOAT32` LE), **Named PDO Signals** parsed from `slaveinfo`, and **Registered Ladder I/O** table.
  4. **Slave Details / スレーブ詳細**: Structured searchable `slaveinfo` TreeTable (`SyncManagers`, `FMMU`, `RxPDO`/`TxPDO` objects, CoE `SDO` dictionary), expand/collapse/copy, and context menu jump to SDO tab.
  5. **SDO Read / Write / CoE Object Dictionary**: Normal and Complete Access (`CA`) SDO read/write supporting `UINT8`, `INT8`, `UINT16`, `INT16`, `UINT32`, `INT32`, `UINT64`, `FLOAT32`, `STRING`, and `RAW_HEX`, ETG / CiA-402 quick presets (`0x1000`–`0x606C`), live per-slave **CoE Object Dictionary Browser**, automatic SDO abort error draining, and 100-entry transaction history.
  6. **Quality & Diagnostics / 品質・詳細診断**: **120-sample dual-panel trend chart (`SoemTrendChartCanvas`)** plotting WKC health and RX frames/sec, **ESC Hardware Error Counters (`0x0300–0x0313`)** with 2-second auto-poll, `(+Δ)` counters & Reset, **ETG.1000 ESC Register Inspector** (`FPRD`/`FPWR` with presets `0x0120` AL Control/Status, `0x0300` Error Counters, `0x0980` DC Sync), and leveled **Event & SOEM Error Log** with auto-drain.

---

## Built-in JavaScript API / 組み込み JavaScript API

When page loading reaches `Worker.State.SUCCEEDED` on a **trusted origin**, DecoTofu binds four built-in objects—`stage`, `ladders`, `soem`, and `dbg`—to `window.<name>` (when `"undefined"`) and calls `setup()` if defined.

* **Path Resolution (`PathResolver`)**: Relative paths passed to `ladders.fileOpen(...)` or `soem.load(...)` check the current working directory first (if the file exists there), then `<appDir>` (if it exists there), defaulting to current directory.
* **Callback Name Validation**: Callback names passed to `ladders.setOnTraceEvent(...)`, `soem.po2so(...)`, and `soem.setNotify*(...)` must match `^[A-Za-z_$][A-Za-z0-9_$]*(\.[A-Za-z_$][A-Za-z0-9_$]*)*\z`.
* **`JsApi` Isolation**: Host lifecycle methods (`initialize`, `state`, `close`) are never exposed on `window.stage`, `window.ladders`, `window.soem`, or `window.dbg`.

---

### `window.stage` (`StageSettingsPlugin` — Main Window / メインウィンドウ制御)

Controls the main application `Stage` (`PopupPolicy.SHARED`) and provides 53 `JsApi` methods. When `stage_ == null`, getters return `null` and actions (except `showLicenses`, `showVersion`, `getVersion`) are no-ops.

```javascript
function setup() {
    stage.setTitle("HMI Console v" + stage.getVersion());
    stage.setTheme("dark");
    stage.setWidth(1280);
    stage.setHeight(800);
    stage.show();
}
```

| Signature / シグネチャ | Description / 説明 |
| :--- | :--- |
| `String stage.getVersion()` | Returns JAR `Implementation-Version`, or `"unknown"` when unpacked.<br>バージョン文字列を返します。 |
| `void stage.showVersion()` | Opens non-blocking Version dialog.<br>バージョンダイアログを表示します。 |
| `void stage.showLicenses()` | Opens searchable/scrollable third-party `LICENSES` dialog.<br>第三者ライセンス全文ダイアログを開きます。 |
| `String stage.getLanguage()` / `String stage.getResolvedLanguage()` / `boolean stage.setLanguage(String lang)` | Gets/sets `"auto"` / `"en"` / `"ja"`, or queries resolved `"en"` / `"ja"`. Syncs UI, console, and plug-ins live.<br>設定言語・解決済み言語の取得と動的切替を行います。 |
| `String stage.getTheme()` / `boolean stage.setTheme(String theme)` | Gets/sets `"light"` or `"dark"`, synchronized across all windows and plug-ins.<br>`"light"` / `"dark"` テーマを取得・設定します。 |
| `Double stage.getZoom()` / `void stage.setZoom(double value)` / `void stage.resetZoom()` | Gets, sets (clamped `0.5`–`2.0`), or resets WebView zoom.<br>WebView 表示倍率を取得・設定・リセットします。 |
| `Boolean stage.isToolbarVisible()` / `void stage.setToolbarVisible(boolean visible)` | Queries/toggles the WebViewer toolbar.<br>ツールバー表示状態を取得・切り替えます。 |
| `Boolean stage.isStatusBarVisible()` / `void stage.setStatusBarVisible(boolean visible)` | Queries/toggles the WebViewer bottom status bar.<br>ステータスバー表示状態を取得・切り替えます。 |
| `void stage.reload()` / `void stage.goHome()` | Reloads active page or navigates to `web/index.html`.<br>現在ページ再読込またはホーム遷移を行います。 |
| `String stage.getPlugins()` | Returns JSON array of loaded, skipped, and failed `web/plugins/*.jar` entries.<br>プラグイン一覧・読込結果の JSON 配列を返します。 |
| `Boolean stage.isShowing()` / `void stage.show()` / `void stage.hide()` | Queries, shows, or hides the main window.<br>ウィンドウ表示状態取得・表示・非表示を行います。 |
| `Boolean stage.isFocused()` / `void stage.requestFocus()` | Queries focus or requests focus.<br>フォーカス確認と要求を行います。 |
| `String stage.getTitle()` / `void stage.setTitle(String title)` | Gets or sets main window title.<br>ウィンドウタイトルを取得・設定します。 |
| `Double stage.getWidth()` / `setWidth(double)` / `getMinWidth()` / `setMinWidth(double)` / `getMaxWidth()` / `setMaxWidth(double)` | Gets or sets width and width limits (px).<br>ウィンドウ幅と最小・最大幅を制御します。 |
| `Double stage.getHeight()` / `setHeight(double)` / `getMinHeight()` / `setMinHeight(double)` / `getMaxHeight()` / `setMaxHeight(double)` | Gets or sets height and height limits (px).<br>ウィンドウ高さと最小・最大高さを制御します。 |
| `Double stage.getOpacity()` / `void stage.setOpacity(double value)` | Gets or sets window opacity (`0.0`–`1.0`).<br>不透明度（`0.0`〜`1.0`）を取得・設定します。 |
| `Boolean stage.isAlwaysOnTop()` / `void stage.setAlwaysOnTop(boolean state)` | Gets or sets always-on-top.<br>最前面固定を取得・設定します。 |
| `Boolean stage.isMaximized()` / `void stage.setMaximized(boolean state)` | Gets or sets maximized state.<br>最大化状態を取得・設定します。 |
| `Boolean stage.isFullScreen()` / `void stage.setFullScreen(boolean state)` | Gets or sets full-screen mode.<br>全画面状態を取得・設定します。 |
| `Boolean stage.isIconified()` / `void stage.setIconified(boolean state)` | Gets or sets minimized state.<br>最小化状態を取得・設定します。 |
| `Double stage.getX()` / `setX(double)` / `getY()` / `setY(double)` | Gets or sets screen coordinates.<br>画面 X/Y 座標を取得・設定します。 |
| `void stage.toBack()` / `void stage.toFront()` | Sends window to back or brings to front.<br>Z オーダーを最背面/最前面へ移動します。 |

---

### `window.ladders` (`LaddersPlugin` — Ladder Window, PLC Engine, Telemetry & Safe Actuation / ラダー制御)

Controls the Ladder Editor (`PopupPolicy.SHARED`, 82 `JsApi` methods), cyclic PLC execution, WebView (`SCR`) and SOEM I/O links, structured inspection, fail-closed safe actuation, and event trace buffers.

#### Recommended Startup Order / 推奨起動順序

1. **`ladders.fileOpen(path)`** (`fileOpen` / `fileNew` invoke `allClear()`, clearing prior SOEM mappings, cycleCount, and trace).
2. **`ladders.registerWeb()`**, **`ladders.registerSoemIn(...)`**, **`ladders.registerSoemOut(...)`**.
3. **`ladders.connect()`** → **`ladders.run()`**.

```javascript
window.onLadderEvent = function (eventJson) {
    var ev = JSON.parse(eventJson);
    console.log("[TRACE]", ev.kind, ev.seq, ev.cycle);
};

function setup() {
    ladders.setIdealCycleTime(10 * 1000 * 1000); // 10 ms in ns
    if (ladders.fileOpen("ladder/machine.json")) {
        ladders.registerWeb();
        ladders.registerSoemIn("X0", 1, 0, 0x01);
        ladders.registerSoemOut("Y0", 1, 0, 0x01);
        if (ladders.connect()) {
            ladders.run();
        }
    }
    ladders.setOnTraceEvent("onLadderEvent");
    ladders.startTrace(JSON.stringify({ maxEntries: 512, epsilon: 0.01 }));
    ladders.setWritableBounds(JSON.stringify({ "D0": { min: 0.0, max: 100.0 } }));
    var res = JSON.parse(ladders.applySafeAction(JSON.stringify({
        inferenceId: "inf-001", writes: { "D0": 45.0 }
    })));
}
```

#### Window Control / ウィンドウ制御 (31 methods)
Unlike `stage`, `isFullScreen`, `setFullScreen`, `isIconified`, and `setIconified` do **not** exist on `window.ladders`.
`isShowing()`, `show()`, `hide()`, `isFocused()`, `requestFocus()`, `getTitle()`, `setTitle(title)`, `getWidth()`, `setWidth(v)`, `getMinWidth()`, `setMinWidth(v)`, `getMaxWidth()`, `setMaxWidth(v)`, `getHeight()`, `setHeight(v)`, `getMinHeight()`, `setMinHeight(v)`, `getMaxHeight()`, `setMaxHeight(v)`, `getOpacity()`, `setOpacity(v)`, `isAlwaysOnTop()`, `setAlwaysOnTop(s)`, `isMaximized()`, `setMaximized(s)`, `getX()`, `setX(v)`, `getY()`, `setY(v)`, `toBack()`, `toFront()`.

#### Settings, Cycle Metrics & Status / 設定・計測・状態 (11 methods)

| Signature / シグネチャ | Return & Behavior / 戻り値・仕様 |
| :--- | :--- |
| `Integer ladders.getHistoryGeneration()` / `void setHistoryGeneration(int)` | Undo/redo history limit (`-1` = unlimited).<br>Undo/Redo 履歴世代数を取得・設定します。 |
| `Long ladders.getIdealCycleTime()` / `void setIdealCycleTime(long ns)` | Target cycle period in **nanoseconds** (`0` = no sleep).<br>目標サイクル周期（ns）を取得・設定します。 |
| `Long ladders.getCycleTime()` / `getMinCycleTime()` / `getMaxCycleTime()` | Measured last/min/max cycle durations in **nanoseconds**.<br>直近・最小・最大サイクル時間（ns）を返します。 |
| `Boolean ladders.isRunning()` / `isChanged()` | Active cycle state and unsaved edit flag.<br>実行中状態および未保存変更の有無を返します。 |
| `Boolean ladders.isScriptEnable()` / `void setScriptEnable(boolean enable)` | Controls whether `SCR` blocks are permitted on `fileOpen`.<br>読込時の `SCR` 許可設定を取得・変更します。 |

#### WebView / SOEM Registration & Direct I/O / 連携・直接 I/O (8 methods)

| Signature / シグネチャ | Return & Behavior / 戻り値・仕様 |
| :--- | :--- |
| `void ladders.registerWeb()` / `void unregisterWeb()` | Attaches/detaches `WebEngine` & load state for `SCR` blocks.<br>`SCR` 用の `WebEngine` 連携を登録・解除します。 |
| `Boolean ladders.registerSoemIn(String addr, int slave, long bitsOffset, long bitsMask)` | Maps EtherCAT slave input bits to a **global** address (non-blank, no leading `.`, no spaces).<br>SOEM 入力ビットをグローバルアドレスへ割り当てます。 |
| `Boolean ladders.registerSoemOut(String addr, int slave, long bitsOffset, long bitsMask)` | Maps a **global** address to EtherCAT slave output bits.<br>グローバルアドレスを SOEM 出力ビットへ割り当てます。 |
| `void ladders.unregisterSoem()` | Clears all SOEM I/O mappings.<br>すべての SOEM I/O 割り当てを解除します。 |
| `Double ladders.getValue(String addr)` / `void setValue(String addr, double val)` | Reads live global value (`null` if missing/local) or stages deferred write into `scriptIoMap_` (**effective on the NEXT cycle**).<br>グローバル値の読取と次サイクル反映の書込を行います。 |
| `String ladders.getComment(String addr)` | Returns address comment (`null` if unset; passing Java `null` throws NPE).<br>アドレスのコメントを返します。 |

#### Execution Lifecycle & File Operations / 実行・ファイル操作 (10 methods)

| Signature / シグネチャ | Return & Behavior / 戻り値・仕様 |
| :--- | :--- |
| `Boolean ladders.connect()` | Compiles all tabs, links runtime I/O maps, and re-applies `registerWeb()`.<br>全タブをコンパイル・接続します（`run()` の前提）。 |
| `Boolean ladders.run()` / `void stop()` | Starts/stops cyclic execution (`run()` requires `!isRunning()` + successful `connect()` + non-empty I/O; `stop()` is non-blocking on FX thread).<br>サイクル実行を開始・停止します。 |
| `Boolean ladders.fileNew()` / `fileOpen(String path)` | Prompts if unsaved, calls `allClear()`, and creates default tab or loads JSON (applying `SCR` prompt/strip rules).<br>新規作成・JSON 読込（既存 SOEM 連携・履歴はリセット）を行います。 |
| `Boolean ladders.fileSave()` / `fileSaveAs()` / `exportPdf()` | Saves JSON or exports ladder diagram PDF.<br>JSON 保存・PDF 出力を行います。 |
| `String ladders.getFileName()` / `getFilePath()` | Returns current filename or path (`<appDir>/ladder` initially).<br>現在のファイル名・パス文字列を返します。 |

#### Telemetry, Structure, Safe Actuation, Trace & Feedback / テレメトリ・安全書込・トレース (22 methods)

| Signature / シグネチャ | Return & Behavior / 戻り値・仕様 |
| :--- | :--- |
| `String ladders.snapshot()` / `snapshot(String filterJson)` | JSON cycle metrics + global I/O values (`filterJson`: array or `{"addresses":[...]}`).<br>サイクル統計とグローバル I/O スナップショットを返します。 |
| `String ladders.addresses()` / `addresses(boolean includeLocal)` | JSON array of addresses, comments, and values (defaults to global only).<br>登録アドレス一覧 JSON を返します。 |
| `String ladders.structure()` / `structure(boolean includeScripts)` | Non-empty compiled/editor ladder blocks per tab (`includeScripts` default `false`).<br>ラダー構成を JSON で返します。 |
| `String ladders.setValues(String valuesJson)` | Atomically writes multiple global values via `setValue` (**bypasses bounds**, no trace event); returns `{"written":N}`.<br>境界チェックなしで一括書込します。 |
| `String ladders.setWritableBounds(String boundsJson)` / `getWritableBounds()` | Configures (`{}` clears) or returns allowlist bounds JSON.<br>`applySafeAction` 用の許可範囲マップを設定・取得します。 |
| `String ladders.applySafeAction(String actionJson)` | Fail-closed atomic validation against `writableBounds` (rejects unconfigured, local `.`, or non-finite values); records `"action"` or `"safety_reject"`.<br>許可範囲内のみを安全に書き込みます。 |
| `String ladders.startTrace()` / `startTrace(String optionsJson)` | Enables cycle delta recording (`maxEntries` `16..10000`, `minIntervalMs` `0..60000`, `epsilon`, `addresses`, `reset`).<br>I/O 変化トレース記録を開始します。 |
| `void ladders.stopTrace()` / `void clearTrace()` | Stops `transition` recording or clears buffer/baseline (`action`/`safety_reject`/`feedback`/`error` always record).<br>トレース停止・バッファクリアを行います。 |
| `String ladders.trace()` / `trace(int limit)` | Non-destructive buffer read (`limit <= 0`: all; `limit > 0`: newest `limit`).<br>蓄積イベントを非破壊で取得します。 |
| `String ladders.drainTrace()` / `drainTrace(int limit)` | Reads undrained events (`seq > cursor`) and advances shared cursor.<br>未読イベントのみを取得しカーソルを進めます。 |
| `String ladders.drainObservations()` / `drainObservations(int limit)` | Same cursor as `drainTrace`; returns JSON array of formatted summary lines.<br>整形済み観測テキスト配列を取得します。 |
| `String ladders.recordFeedback(String feedbackJson)` | Appends `"feedback"` event (`inferenceId`, `prompt`, `reward`, `note`, `correction`).<br>フィードバックイベントを記録します。 |
| `Boolean ladders.setOnTraceEvent(String callbackName)` | Queues up to `64` trace events (drops oldest on overflow) invoking `callbackName(eventJsonString)` on FX thread.<br>トレース通知 JS コールバックを設定（`null` で解除）します。 |

* **JSON Schemas (`Gson`, HTML escaping disabled) & Safety Notes**:
  * `snapshot([filterJson])`: `filterJson` accepts `null`, `["X0","Y0"]`, or `{"addresses":["X0"]}`; returns `{"running", "cycleCount", "cycleTimeNs", "minCycleTimeNs", "maxCycleTimeNs", "timestampMs", "io": [{"address","comment","value","ld","rising","falling"}]}`.
  * `addresses([includeLocal])`: returns `[{"scope":"global"|"local", "tabIndex":0|n, "address", "comment", "value"}]`.
  * `structure([includeScripts])`: returns `{"tabs":N, "ladders":[{"index","name","columns","rows","blocks":[{"col","row","block","command","address","comment","blockValue","functions","script"}]}]}`.
  * `setWritableBounds(boundsJson)`: accepts `{}` (clear) or `{"D0":{"allow":true,"min":0,"max":100}, "OLD":null}`; `applySafeAction(actionJson)` accepts `{"inferenceId","prompt","note","writes":{"D0":45}}` (or flat) and returns `{"applied", "rejected", "written"|"reason", "writes", "inferenceId"}` (**fail-closed** if bounds unconfigured).
  * `startTrace([optionsJson])`: accepts `{"maxEntries":512,"minIntervalMs":0,"epsilon":0.0,"addresses":null,"reset":false}`. Events returned by `trace`/`drainTrace`/`setOnTraceEvent(fn(json))` carry `seq`, `cycle`, `timestampMs`, `kind` (`transition` / `error` / `action` / `safety_reject` / `feedback`). `setValue`/`setValues`/`applySafeAction` stage writes in `scriptIoMap_` and take effect on the **next ladder cycle**.

---

### `window.soem` (`SoemPlugin` — EtherCAT Master / EtherCAT マスタ制御)

Exposes 41 `JsApi` methods bridging `DecoTofu-SOEM` via JNR-FFI (`PopupPolicy.SHARED`).

> [!IMPORTANT]
> Call `soem.setNotify*(...)` **after** `soem.start(...)` / `soem.start_redundant(...)` succeeds (`SoemEcatCheck` is created inside `start()`). Call `setOverlappedMode`, `setPackedMode`, and `po2so` **after `init()` and before `start()`**.
>
> `soem.setNotify*(...)` は必ず `soem.start(...)` / `soem.start_redundant(...)` 成功**後**に登録してください。`setOverlappedMode`・`setPackedMode`・`po2so` は `init()` 後・`start()` 前に呼び出してください。

```javascript
window.onSlavePo2So = function (slave) {
    soem.dcsync0(slave, true, 1000000, 0);
    return 1;
};
window.onSlaveLost = function (slave) { console.error("Lost:", slave); };
window.onAllResumed = function () { console.log("All OP"); };

function setup() {
    if (!soem.load("decotofusoem.dll")) return;
    var adapters = JSON.parse(soem.find_adapters());
    if (!soem.init(4096)) return;
    soem.setOverlappedMode(false);
    soem.po2so(1, 0x00000002, 0x03f03052, "onSlavePo2So");
    if (soem.start(Object.values(adapters)[0], 1000000)) {
        soem.setNotifyErrorLost("onSlaveLost");
        soem.setNotifyMessageAllSlavesResumedOperational("onAllResumed");
        console.log(JSON.parse(soem.slaveinfo(false, true)));
        soem.out(1, 0, 0x01, 1);
    }
}
```

#### Library, Lifecycle, Configuration & DC (16 methods)

| Signature / シグネチャ | Return & Behavior / 戻り値・仕様 |
| :--- | :--- |
| `Boolean soem.load(String libraryPath)` | Loads shared library once via `PathResolver` and verifies ABI (`EC_MAXSLAVE=200`, `EC_MAXGROUP=2`).<br>共有ライブラリをロードし ABI 整合性を検証します（1 回限り）。 |
| `Boolean soem.isLoaded()` / `isRunning()` / `String version()` | Queries load/OP run status and `ec_version()` string.<br>読込・稼働状態および SOEM バージョン文字列を返します。 |
| `Boolean soem.init(int size)` | Allocates context, parcel, and `size`-byte IO map.<br>指定バイト数の IO マップとコンテキストを確保します。 |
| `Boolean soem.setOverlappedMode(boolean)` / `isOverlappedMode()` | Configures/queries overlapped IO map (`init()`..`start()` window).<br>Overlapped IO マップ設定を取得・変更します。 |
| `Boolean soem.setPackedMode(boolean)` / `isPackedMode()` | Configures/queries packed PDO mapping (`init()`..`start()` window).<br>Packed PDO マッピング設定を取得・変更します。 |
| `Boolean soem.po2so(int slave, long eep_man, long eep_id, String func)` | Registers PRE_OP→SAFE_OP JS hook `func(slave)` (`500 ms` FX timeout; vendor/product mismatch aborts `start()`).<br>PRE_OP→SAFE_OP フック関数を登録します。 |
| `Boolean soem.start(String ifname, long cycletime)` / `start_redundant(ifname, ifname2, cycletime)` | Configures slaves through `SAFE_OP`→`OPERATIONAL` and starts cyclic/monitor threads (`cycletime` in **ns**).<br>シングルまたは二重化 NIC で通信を開始します。 |
| `Boolean soem.stop()` | Stops threads, sets slaves to `INIT`, frees context/parcel while keeping the library loaded (`init()` can run again).<br>通信を停止しライブラリを保持したままコンテキストを解放します。 |
| `Boolean soem.enableCyclicMailbox(int slave)` | Enables SOEM 2.0 cyclic mailbox polling on `slave`.<br>サイクリックメールボックス処理を有効化します。 |
| `Boolean soem.dcsync0(int slave, boolean act, long cyclTime, int cyclShift)` / `dcsync01(slave, act, cyclTime0, cyclTime1, cyclShift)` | Configures Distributed Clocks `SYNC0`/`SYNC01` (`cyclTime*` uint32 **ns**).<br>DC `SYNC0`/`SYNC01` 同期を設定します。 |

#### Status, Diagnostics & Error Queue (9 methods)

| Signature / シグネチャ | Return & Behavior / 戻り値・仕様 |
| :--- | :--- |
| `Integer soem.slavecount()` / `state(int slave)` | Discovered slave count and EtherCAT AL state (`0x00` NONE, `0x01` INIT, `0x02` PRE_OP, `0x03` BOOT, `0x04` SAFE_OP, `0x08` OP, `0x10` ERROR/ACK).<br>スレーブ数および状態コードを返します。 |
| `Boolean soem.islost(int slave)` / `docheckstate()` | Per-slave lost flag and group 0 check request flag.<br>スレーブロスト・状態検査要求フラグを返します。 |
| `Integer soem.wkc()` / `expectedWkc()` / `Long dcTime()` | Last WKC, expected WKC, and DC master time (**ns**).<br>WKC・期待 WKC・DC 時刻（ns）を返します。 |
| `Boolean soem.isError()` / `String popError()` | Checks error list and pops formatted error string.<br>エラー有無確認および 1 件取り出しを行います。 |

#### Notification Callbacks / 通知コールバック (7 methods)

| Method / メソッド | JS Callback Call / JS 呼出 | Condition / 発生条件 |
| :--- | :--- | :--- |
| `setNotifyErrorSafeOpError(func)` | `func(slave)` | Slave enters `SAFE_OP + ERROR` (`0x14`) → acknowledged. |
| `setNotifyWarningSafeOp(func)` | `func(slave)` | Slave in `SAFE_OP` (`0x04`) → requested back to `OP`. |
| `setNotifyMessageReconfigured(func)` | `func(slave)` | Slave reconfigured successfully. |
| `setNotifyErrorLost(func)` | `func(slave)` | Slave becomes `NONE` (`0x00`), marked lost. |
| `setNotifyMessageFound(func)` | `func(slave)` | Previously lost slave responds again. |
| `setNotifyMessageRecovered(func)` | `func(slave)` | Previously lost slave recovered cleanly. |
| `setNotifyMessageAllSlavesResumedOperational(func)` | `func()` | All slaves in group 0 returned to `OPERATIONAL`. |

#### SDO, Process Data I/O & Discovery (9 methods)

| Signature / シグネチャ | Return & Behavior / 戻り値・仕様 |
| :--- | :--- |
| `Byte[] soem.sdoRead(int slave, int idx, int sub, int byteSize)` / `sdoReadCA(...)` | CoE SDO upload (normal / Complete Access, `700 ms` timeout). Returns signed `Byte[]` or `null`.<br>通常 / CA の SDO 読込を行います。 |
| `Integer soem.sdoWrite(int slave, int idx, int sub, int byteSize, Object val)` / `sdoWriteCA(...)` | CoE SDO download returning WKC (`byteSize` must be `1`/`2`/`4`/`8` for numeric `val`; ignored for `Array`/`Uint8Array`/`byte[]`).<br>通常 / CA の SDO 書込を行い WKC を返します。 |
| `Long soem.in(int slave, long bitsOffset, long bitsMask)` / `outs(...)` | Reads up to 64 masked bits from slave **input** (`Ibits`) or **output** (`Obits`) map.<br>スレーブ入力/出力プロセスデータを読み取ります。 |
| `Long soem.out(int slave, long bitsOffset, long bitsMask, long value)` | Queues async masked output write to cyclic thread; **returns byte offset in group output map**, not written value.<br>出力マップへの非同期ビット書込を予約します（戻り値はバイトオフセット）。 |
| `String soem.find_adapters()` / `slaveinfo(boolean printSDO, boolean printMAP)` | Returns `{description: adapterName}` JSON object, or structured `SlaveCount`/`ExpectedWKC`/`Slavelist` (`SMlist`, `FMMUlist`, `RxPDOlist`, `TxPDOlist`, `SDO`) JSON.<br>アダプタ一覧 JSON またはスレーブ構成 JSON を返します。 |

> [!NOTE]
> For Java extensions and internal diagnostics, `Soem` (`ken.mizoguch.soem.Soem`) additionally provides `busSnapshot()`, `readSlaveInputsBytes()`, `readSlaveOutputsBytes()`, `refreshSlaveStates()`, `requestSlaveState()`, `reconfigSlave()`, `recoverSlave()`, `readAllEscErrorCounters()`, `resetEscErrorCounters()`, `readEscRegister()`, `writeEscRegister()`, `readSlaveObjectDictionary()`, `popAllErrors()`, `probeAdapter()`, and `addMonitorListener()`/`removeMonitorListener()` (`SoemDiagnostics`).

---

### `window.dbg` (`Dbg` DevTools — Built-in DevTools / 内蔵開発者ツール)

Built-in 7-tab DevTools debugger & WebAuto authoring Studio (`PopupPolicy.ISOLATED`), accessible from the WebViewer toolbar/menu or `F12` / `Ctrl+Shift+I` (and programmatically on trusted pages via `window.dbg`, `PageJsApi` 29 methods).

* **7 Tabs**: `Console` (with live ES5 REPL & `$0`), `Elements` (live DOM inspection, box model, inline/matched/computed styles, ranked `WebAuto` selectors & quick step insertion), `Sources` (inline/external search & hot edits), `Network` (`XHR`/`fetch` & resource timings), `Storage` (`localStorage` / `sessionStorage` / cookies), `WebAuto` (Studio tab connecting to `WebAutoDebugBridge` via `WebViewerDebugHost` for recording, selector picking, step editing, single-step & full replay, JSON/JS export), and `About`.
* **Key Methods (`PageJsApi`)**: `devtools()`, `devtoolsClose()`, `isDevtools()`, `setConsoleHook(state)`, `isConsoleHook()`, `journal(kind, limit)`, `cmd(name, arguments)`, `clear()`, `clearConsole()`, `clearNetwork()`, `copyText(text)`, `save(kind, file)`, `exportJournal(kind)`, `setConsoleOut(state)`, `isConsoleOut()`, `debug(v)`/`info(v)`/`log(v)`/`warn(v)`/`error(v)`, `firebug()`, `attachWebAuto(sessionId)`/`detachWebAuto()`/`attachedSession()`, `status()`, `lastError()`, `version()`, `licenses()`.
* **Standalone Harness**: Run `ken.mizoguch.webviewer.dbg.Dbg` directly (`java -cp target/DecoTofu.jar ken.mizoguch.webviewer.dbg.Dbg sample.html`) to test DevTools against bundled sample pages.

---

## Wiki & Examples / Wiki とサンプル

* **DecoTofu Wiki**: [https://github.com/mizoguch-ken/DecoTofu/wiki](https://github.com/mizoguch-ken/DecoTofu/wiki)
  * **Application**: [Build and Run](https://github.com/mizoguch-ken/DecoTofu/wiki/BuildAndRun), [WebViewer](https://github.com/mizoguch-ken/DecoTofu/wiki/WebViewer), [Script API](https://github.com/mizoguch-ken/DecoTofu/wiki/ScriptAPI), [Plug-ins](https://github.com/mizoguch-ken/DecoTofu/wiki/Plugins)
  * **Ladder Logic**: [Ladders](https://github.com/mizoguch-ken/DecoTofu/wiki/Ladders)
  * **EtherCAT**: [EtherCAT](https://github.com/mizoguch-ken/DecoTofu/wiki/EtherCAT) ([GcodeFX EtherCAT](https://github.com/mizoguch-ken/GcodeFX/wiki/EtherCAT))
  * **Plug-ins**: [Serial](https://github.com/mizoguch-ken/DecoTofu/wiki/Serial), [OnlineArt](https://github.com/mizoguch-ken/DecoTofu/wiki/OnlineArt), [Db](https://github.com/mizoguch-ken/DecoTofu/wiki/Db), [File](https://github.com/mizoguch-ken/DecoTofu/wiki/File), [Ftp](https://github.com/mizoguch-ken/DecoTofu/wiki/Ftp), [Jasper](https://github.com/mizoguch-ken/DecoTofu/wiki/Jasper), [WebCam](https://github.com/mizoguch-ken/DecoTofu/wiki/WebCam), [Dbg](https://github.com/mizoguch-ken/DecoTofu/wiki/Dbg), [CapAi](https://github.com/mizoguch-ken/DecoTofu/wiki/CapAi), and `Llm` / `Printer` / `WebAuto` in [WebPlugins](https://github.com/mizoguch-ken/WebPlugins).

---

## Licenses / ライセンス

* **DecoTofu**: All rights and copyright to the DecoTofu source code are reserved by the author (`mizoguch-ken`).
  * **DecoTofu 本体**: DecoTofu のソースコードに関する著作権は作者（`mizoguch-ken`）に留保されます。
* **Third-Party Libraries** (full texts in [src/main/resources/LICENSES](src/main/resources/LICENSES) and via `stage.showLicenses()`):

| Component / コンポーネント | License / ライセンス |
| :--- | :--- |
| **SOEM (Simple Open EtherCAT Master Library)** | Dual-licensed: GPL-3.0 or Commercial License (Beckhoff Automation GmbH EtherCAT Master License required for EtherCAT network masters) |
| **Java Diff Utils** | Apache-2.0 |
| **Gson** | Apache-2.0 |
| **JNR-FFI, JFFI** | Apache-2.0 or LGPL-3.0 or later |
| **JNR a64asm** | Apache-2.0 |
| **JNR x86asm** | MIT |
| **Apache PDFBox (including FontBox)** | Apache-2.0 |
| **Apache Commons Logging** | Apache-2.0 |
| **ASM (`asm`, `asm-analysis`, `asm-commons`, `asm-tree`, `asm-util`)** | BSD-3-Clause |
| **Myrica, MyricaM (based on M+ FONTS)** | SIL Open Font License 1.1 and M+ FONTS notice |
| **Ace Editor (`web/`, ace-builds 1.44.0)** | BSD-3-Clause ([web/LICENSE](web/LICENSE)) |
| **Firebug Lite (`firebug-lite/`)** | BSD-3-Clause ([licenses.txt](src/main/resources/ken/mizoguch/webviewer/dbg/licenses.txt)) |

* **JavaFX**: Provided by the JDK (`OpenJFX`, GPL-2.0 with Classpath Exception).
* **SOEM Shared Library**: Not bundled; built separately from [DecoTofu-SOEM](https://github.com/mizoguch-ken/DecoTofu-SOEM).
