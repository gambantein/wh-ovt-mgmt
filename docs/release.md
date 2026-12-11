# リリース手順書（実機への配布）

- 作成日: 2026-12-10
- 対象: 倉庫在庫管理アプリ（`io.github.gambantein.whovtmgmt`）
- 関連: [テスト手順書](testing.md)

Google Play を使わずに、署名付きのリリース APK を作って社内の実機に入れる手順です。
Google Play の内部テスト版で配る場合は、[Google Play 内部テスト版での配布手順書](play-internal-testing.md) を見てください。

---

## 1. 全体の流れ

| 手順 | 頻度 | 章 |
|------|------|----|
| 署名鍵（キーストア）を作る | **初回だけ** | 2章 |
| バージョン番号を上げる | リリースのたび | 3章 |
| 署名付きリリース APK を作る | リリースのたび | 4章 |
| 実機へ転送してインストールする | リリースのたび | 5章 |
| 動作を確かめる | リリースのたび | 6章 |

---

## 2. 署名鍵（キーストア）を作る（初回だけ）

Android のアプリは、作った人の鍵で署名しないとインストールできません。**アプリを更新するときは、毎回同じ鍵で署名する必要があります。**

> **重要**
> - 鍵ファイル（`.jks`）とパスワードを失うと、**入っているアプリを更新できなくなります**。その場合はアプリを一度削除して入れ直すことになり、端末内のデータ（品物・写真）はすべて消えます。
> - 鍵ファイルは、リポジトリの**外**に置き、別の場所（社内の安全な保管場所など）にも控えを取ってください。
> - 鍵ファイルとパスワードは Git に入れません（`.gitignore` で `*.jks`・`*.keystore`・`keystore.properties` を除外済み）。

### 方法A：Android Studio で作る

1. 「Build → Generate Signed App Bundle or APK」を選ぶ。
2. 「APK」を選んで「Next」。
3. 「Key store path」の下の「Create new...」を押す。
4. 次のように入れて「OK」。

| 欄 | 入れるもの |
|----|-----------|
| Key store path | リポジトリの外の場所（例：`ドキュメント/keys/whovt-release.jks`） |
| Password / Confirm | キーストアのパスワード |
| Alias | 鍵の名前（例：`whovt`） |
| Password / Confirm（Key 側） | 鍵のパスワード（キーストアと同じでよい） |
| Validity (years) | 25 以上（期限が切れると更新できなくなる） |
| Certificate | 名前・組織名など（少なくとも1つ） |

5. そのまま 4章の方法A に進めます。

### 方法B：コマンドで作る

JDK に付いている `keytool` を使います（Android Studio 付属の JDK にもあります）。

```bash
keytool -genkeypair -v -keystore ~/keys/whovt-release.jks -storetype PKCS12 -alias whovt -keyalg RSA -keysize 4096 -validity 10000
```

パスワードと名前などを聞かれるので、順に入れます。

---

## 3. バージョン番号を上げる

`app/build.gradle.kts` の次の2つを書き換えます。

```kotlin
versionCode = 2        // 整数。リリースのたびに必ず1以上増やす
versionName = "0.2.0"  // 画面の「アプリ情報」に出る版の名前
```

- `versionCode` が前より大きくないと、更新としてインストールできません（`INSTALL_FAILED_VERSION_DOWNGRADE`）。
- 書き換えたらコミットしておきます。

---

## 4. 署名付きリリース APK を作る

### 方法A：Android Studio で作る

1. 「Build → Generate Signed App Bundle or APK」→「APK」→「Next」。
2. 2章で作った鍵ファイル・パスワード・Alias を選んで「Next」。「Remember passwords」は共用の PC では使わないでください。
3. Build Variants で「release」を選び、「Create」を押す。
4. できあがると右下に通知が出ます。「locate」で、できた APK（標準では `app/release/app-release.apk`）を開けます。

### 方法B：コマンドで作る

コマンドで作るときは、鍵の場所とパスワードを書いたファイルを、リポジトリ直下に `keystore.properties` という名前で置きます。このファイルは Git に入りません。

```properties
storeFile=/Users/yourname/keys/whovt-release.jks
storePassword=キーストアのパスワード
keyAlias=whovt
keyPassword=鍵のパスワード
```

- `storeFile` は絶対パスか、リポジトリ直下からの相対パスで書きます。Windows では `C:/Users/yourname/keys/whovt-release.jks` のように `/` で区切ります。
- このファイルがあると、`app/build.gradle.kts` が読み込んでリリース版に署名します。

次のコマンドで作ります（Windows では `gradlew.bat`）。

```bash
./gradlew :app:assembleRelease
```

できあがる場所：`app/build/outputs/apk/release/app-release.apk`

`keystore.properties` がないと、署名なしの `app-release-unsigned.apk` ができます。これはインストールできません。

### 署名を確かめる（任意）

Android SDK の `build-tools` にある `apksigner` で確かめられます。

```bash
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

`Verified using v2 scheme (APK Signature Scheme v2): true` と、2章で入れた名前（`Signer #1 certificate DN`）が出れば正しく署名されています。

### リリース版について

- リリース版はコードを縮小・難読化（R8）しているので、デバッグ版では出ない不具合が出ることがあります。**リリース版で 6章の動作確認を必ず行います。**
- APK の大きさは約 68MB です（2026-12-10 時点）。このうち約 35MB はエミュレータ用（x86・x86_64）の部品です。実機だけに配るなら、これを外して小さくできます（必要なら相談してください）。

---

## 5. 実機へ転送してインストールする

### 5.1 最初に確かめること

| 確かめること | 理由 |
|-------------|------|
| 端末が Android 8.0 以上か | それより古い端末には入らない |
| **デバッグ版が入っていないか** | デバッグ版とリリース版は署名が違うので、上書きできない（`INSTALL_FAILED_UPDATE_INCOMPATIBLE`）。デバッグ版を削除してから入れる。**削除するとデータは消える** |
| 前のリリース版が入っているなら、同じ鍵で署名したか | 同じ鍵・大きい `versionCode` なら、データを残したまま更新できる |

このアプリは端末内のデータを Google のバックアップの対象外にしています。アプリを削除すると、品物と写真のデータは元に戻せません。

### 5.2 方法A：USB でつないで adb で入れる（おすすめ）

1. 端末の「開発者向けオプション → USB デバッグ」を ON にし、PC と USB でつなぐ。端末に出る確認で「許可」を選ぶ。
   - 開発者向けオプションが見当たらないときは、「設定 → 端末情報」でビルド番号を7回タップすると出ます。
2. つながっているか確かめる。`device` と出れば OK です（`unauthorized` なら端末の確認画面で許可する）。

```bash
adb devices
```

3. インストールする。`-r` を付けると、入っている同じアプリをデータを残したまま更新します。

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

`Success` と出れば完了です。

`adb` は Android SDK の `platform-tools` フォルダにあります。SDK の場所は、Android Studio の「Settings → Languages & Frameworks → Android SDK」で確かめられます。

| OS | adb の場所の例 |
|----|---------------|
| Windows | `C:\Users\<ユーザー名>\AppData\Local\Android\Sdk\platform-tools\adb.exe` |
| macOS | `~/Library/Android/sdk/platform-tools/adb` |

### 5.3 方法B：APK ファイルを端末に送って入れる

USB デバッグを使わない方法です。複数の端末に配るときにも使えます。

1. APK を端末に送る（どれか1つ）。
   - USB でつなぎ、端末側で「ファイル転送」を選んで、端末の `Download` フォルダにコピーする。
   - 社内の共有ドライブやメールなどで送り、端末でダウンロードする。
2. 端末の「ファイル」アプリで `app-release.apk` をタップする。
3. 「この提供元からの不明なアプリをインストールすることは許可されていません」と出たら、「設定」→「この提供元のアプリを許可」を ON にして戻る。
4. 「インストール」を押す（更新のときは「更新」）。
5. Google Play プロテクトの警告が出たときは、「詳細」→「インストールする」を選ぶ。

インストールが終わったら、3. で ON にした「この提供元のアプリを許可」は OFF に戻しておくと安全です。

> **Android の開発者確認制度について（2026-12-10 時点）**
> Google は、Play ストア以外から入れるアプリにも開発者の登録を求める仕組みを順に始めています。
> - 2026年9月30日から、ブラジル・インドネシア・シンガポール・タイで始まりました。2027年以降に全世界へ広げる予定と発表されています。
> - 日本はまだ対象ではないので、方法B はいまのところそのまま使えます。全世界に広がった後は、未登録の開発者のアプリはこの方法で入れられなくなる見込みです。
> - **adb でのインストール（方法A）は、この仕組みの後も使えると発表されています。**
> - 配り方を変える必要が出たときは、開発者の登録か、社内向けの配布方法（Google Play の限定公開など）を検討します。

---

## 6. 動作を確かめる

インストールしたら、[テスト手順書](testing.md) の4章のうち、少なくとも次を**リリース版で**行います。

| 項目 | 確かめること |
|------|-------------|
| A-1〜A-3 | 起動とカメラの許可 |
| B-1〜B-6 | 撮影から追加・保存 |
| D-1・D-3 | バーコードの読み取りと台帳からの自動入力 |
| E-2〜E-4 | 写真から文字を拾う |
| H-3・H-4 | 入庫・出庫 |
| J-1 | スキャン検索 |

あわせて、「設定 → アプリ → 倉庫在庫管理 → アプリ情報」で、版が 3章で書き換えた `versionName` になっているかも見ます。

---

## 7. 困ったとき

| 表示・症状 | 原因 | 対処 |
|-----------|------|------|
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE`／「既存のパッケージと競合するため、アプリはインストールされませんでした」 | 入っているアプリと署名が違う（デバッグ版が入っている、別の鍵で作った） | 入っているアプリを削除してから入れる（データは消える）。いつもの鍵で作り直す |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | `versionCode` が入っているものより小さい | 3章で `versionCode` を上げて作り直す |
| `INSTALL_PARSE_FAILED_NO_CERTIFICATES`／「パッケージが無効」 | 署名なしの APK（`app-release-unsigned.apk`）を入れようとした | 4章で署名付きを作る |
| `INSTALL_FAILED_OLDER_SDK` | 端末が Android 8.0 より古い | Android 8.0 以上の端末を使う |
| `adb devices` に何も出ない | USB デバッグが OFF、ケーブルが充電専用、ドライバがない（Windows） | 設定とケーブルを確かめる。Windows は端末メーカーの USB ドライバを入れる |
| `adb devices` に `unauthorized` と出る | 端末で PC を許可していない | 端末に出ている確認で「許可」を押す |
| デバッグ版では動くのに、リリース版だけ落ちる | R8 の縮小で必要なコードが消えた可能性（実例：ML Kit の部品の登録クラスのコンストラクタが消え、バーコードの読み取りを開くと落ちた。`app/proguard-rules.pro` で直した） | 落ちたときの操作と、アプリの「エラーの記録」または `adb logcat` の出力を添えて報告する。下の「落ちたときの記録を読む」で元の名前に戻せる |
| 鍵ファイルかパスワードをなくした | — | 更新はできない。アプリを削除して新しい鍵で入れ直す（データは消える）。今後に備えて鍵の控えを取る |

### 落ちたときの記録を読む（リリース版）

リリース版は R8 でクラス名などが縮められているため、落ちたときの記録は `qo.<init>` のような名前になります。ビルドしたときにできる対応表で元に戻せます。

1. **リリース版を作るたびに** `app/build/outputs/mapping/release/mapping.txt` を、`versionName` ごとに分けて保管する（次にビルドすると上書きされます）。
2. 記録（「エラーの記録」で送られた文面、または `adb logcat` の出力）をファイルに保存する（例：`crash.txt`）。
3. Android SDK の `cmdline-tools` にある `retrace` で元に戻す。

```bash
retrace mapping.txt crash.txt
```

記録の `r8-map-id-…` と、`mapping.txt` の先頭にある `pg_map_id` が同じなら、その版の対応表です。

---

## 参考資料

- [Android developer verification（Android Developers）](https://developer.android.com/developer-verification/guides?authuser=4)
- [Android developer verification: Rolling out to all developers（Android Developers Blog）](https://developer.android.com/blog/posts/android-developer-verification-rolling-out-to-all-developers-on-play-console-and-android-developer-console)
- [Android developer verification（Android Developers Blog, 2026年6月）](https://android-developers.googleblog.com/2026/06/android-developer-verification.html)
