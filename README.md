# wh-ovt-mgmt

倉庫内の品物を写真付きで登録し、入庫・出庫で数量を管理する Android アプリ。

- 設計書: [docs/design.md](docs/design.md)
- 画面デザイン: [docs/screen-design.pptx](docs/screen-design.pptx)
- 検討資料: [バーコード](docs/barcode-study.md)／[写真から読み取り](docs/image-recognition-study.md)／[バックアップ・復元](docs/backup-study.md)
- テスト手順書: [docs/testing.md](docs/testing.md)（自動テストの流し方と、実機での手動テスト項目）
- リリース手順書: [docs/release.md](docs/release.md)（署名付きリリース APK の作り方と、実機へのインストール）
- Google Play 内部テスト版での配布手順書: [docs/play-internal-testing.md](docs/play-internal-testing.md)（AAB の作り方と、社内の人だけに Play で配る方法）

## 構成

| 区分 | 内容 |
|------|------|
| 言語・UI | Kotlin、Jetpack Compose（Material 3） |
| 構成 | MVVM、Hilt、Navigation Compose（Single Activity） |
| データ | Room（品物・バーコード台帳）、DataStore（一覧の並べ替え・表示設定） |
| カメラ・読み取り | CameraX、ML Kit（バーコード・日本語の文字認識。どちらもモデル同梱で端末内処理） |
| 対応 OS | Android 8.0（API 26）以上。compileSdk 37.2、targetSdk 37 |

## ビルド

JDK 17 以上と Android SDK（Platform 37.2、Build-Tools 37）が必要です。

```bash
./gradlew :app:assembleDebug
```

```bash
./gradlew :app:testDebugUnitTest
```

単体テストには、Robolectric でアプリの画面を動かすテスト（`ui/AppFlowTest`）が含まれ、画面の画像を `app/build/screenshots/` に保存します。その時点の画像を [docs/screenshots](docs/screenshots) に置いています（カメラを使う画面は含みません）。

DB の実機テストは、端末かエミュレータをつないで実行します。

```bash
./gradlew :app:connectedDebugAndroidTest
```

## ソースの場所

```
app/src/main/java/io/github/gambantein/whovtmgmt/
├── data/        Room・写真の保存・表示設定・バーコード・文字認識
├── domain/      データの型・並べ替え・自動入力のルール
├── navigation/  画面遷移
└── ui/          画面（list・detail・form・camera・scan・textpick）
```
