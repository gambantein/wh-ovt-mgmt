# 倉庫在庫管理アプリ（wh-ovt-mgmt）設計書

- 版数: 1.2（エラーの記録、カメラを起動できないときの扱いを追加）
- 作成日: 2026-12-10
- 対象: Android スマートフォン / タブレット

---

## 1. 概要

倉庫内の品物を写真付きで登録し、一覧・詳細表示、入庫・出庫による数量管理を行う Android アプリ。
データは端末内に保存する（オフラインで完結。サーバー連携は初版の対象外）。

### 1.1 機能一覧

| No | 機能 | 概要 |
|----|------|------|
| F1 | 品物追加（写真先行） | 撮影 → 管理項目入力 → 保存。入庫日=当日、数量=1 を自動入力 |
| F2 | 品物追加（入力先行） | 管理項目入力 → 撮影 → 保存。入庫日=当日、数量=1 を初期値として入力済み。撮影せずに「写真なしで保存」もできる |
| F3 | 一覧表示 | 品物をリスト表示 |
| F4 | ソート | 商品名正式名称 / 商品名略称 / メーカー名 / 出庫日 / 入庫日 で並べ替え |
| F5 | 表示項目設定 | 一覧の各行に表示する項目を個別に ON/OFF（正式名称・略称・メーカー名・種類・製造年月日・タグ・出庫日・入庫日） |
| F6 | 行選択 | 各行先頭のチェックボックスで単一選択（別行を選ぶと前の選択は解除） |
| F7 | 詳細表示 | 行を選択して「詳細」ボタン → 写真を含む全項目を詳細ダイアログに表示 |
| F8 | 入庫 | 詳細ダイアログの「入庫」で数量+1、入庫日=当日 |
| F9 | 出庫 | 詳細ダイアログの「出庫」で数量−1、出庫日=当日 |
| F10 | 編集 | 詳細ダイアログの「編集」から全管理項目を修正。写真の撮り直しも可能 |
| F11 | 削除 | 詳細ダイアログの「削除」から確認のうえ品物と写真を削除 |
| F12 | バーコード入力 | 入力フォームでバーコード（JAN・QR）を読み取って保存。過去に同じバーコードで登録した品物があれば、正式名称・略称・メーカー名を自動入力 |
| F13 | スキャン検索 | 一覧画面でバーコードを読み取り、該当する品物を探して詳細を開く |
| F14 | 写真から文字を拾う | 商品写真の文字を端末内で読み取って枠で表示し、タップした文字を正式名称・略称・メーカー名に入れる |
| F15 | バックアップ | 全データ（品物・バーコード台帳・写真・一覧の設定）を1つの ZIP ファイルに書き出す。保存先は利用者が選ぶ（Google ドライブなど社外のクラウドも可） |
| F16 | 復元 | バックアップファイルを読み込み、今のデータをすべて置き換える（機種変更・故障時の移行用） |
| F17 | CSV 書き出し | 品物の一覧を Excel で開ける CSV ファイルに書き出す |
| F19 | タグ | 品物を分類するタグを1つ付けられる。「小説」「コミック」「CD」「DVD」「プラモデル」「雑誌」を最初から用意し、タグの追加・削除ができる。一覧のソート項目・表示項目にも使う |
| F20 | 検索 | 正式名称・略称（部分一致／完全一致）、タグ、種類、入庫日・出庫日（期間）で一覧を絞り込む。入力した条件はすべて満たすもの（AND） |
| F21 | 製造年月日・種類 | 製造年月日と種類（書籍／その他）を管理する。種類が書籍なら、名前などの見出しを書籍名・著者・出版社・出版年月日に変える |
| F22 | ISBN から書籍情報 | 読み込んだバーコードが ISBN なら、書籍DB（openBD → 国立国会図書館サーチ → Google Books）から書籍名・出版社・著者・出版年月日を取り出して入れ、種類を書籍にする。表紙の画像があれば品物の写真にする |
| F18 | 自動バックアップ | 毎日・毎週（曜日）・毎月（日にち）と時刻を決めて、選んだフォルダに自動でバックアップし、指定した世代数だけ残す |

---

## 2. 技術選定

| 区分 | 採用技術 | 理由 |
|------|----------|------|
| 言語 | Kotlin | Android 標準 |
| UI | Jetpack Compose + Material 3 | 宣言的UIで一覧・ダイアログ・状態管理が簡潔 |
| アーキテクチャ | MVVM + 単方向データフロー（UDF） | Google 推奨構成。テスト容易 |
| 画面遷移 | Navigation Compose（Single Activity） | 追加フローをネストグラフで管理 |
| DB | Room（SQLite） | 型安全・Flow で変更を自動反映 |
| 設定保存 | DataStore（Preferences） | ソート条件・表示項目設定の永続化 |
| カメラ | CameraX | アプリ内で撮影〜入力を途切れなく行える。端末差を吸収 |
| バーコード読み取り | ML Kit Barcode Scanning（モデル同梱版 `com.google.mlkit:barcode-scanning`） | 端末内で処理するので無料・オフライン。Google Play 開発者サービスに依存しない |
| 文字認識 | ML Kit Text Recognition v2 日本語（モデル同梱版 `com.google.mlkit:text-recognition-japanese`） | 日本語と英数字を端末内で読める。無料・オフライン・写真を外部に送らない |
| 書籍DB | openBD（主）→ 国立国会図書館サーチ OpenSearch → Google Books API（API キーがあるときだけ） | ISBN だけを送って書籍情報を受け取る（3.13） |
| 画像表示 | Coil | Compose 対応、縮小デコード・キャッシュ |
| DI | Hilt | ViewModel / Repository の依存注入 |
| 日付 | `java.time.LocalDate` | minSdk 26 以上で標準利用可 |
| 自動バックアップの実行 | WorkManager（`androidx.work:work-runtime-ktx`） | アプリを閉じていても・端末を再起動しても予定どおり動く |
| ファイルの保存先 | Storage Access Framework（`androidx.documentfile`） | 端末・SD カード・Google ドライブなどを利用者が選べる。ストレージ権限が要らない |
| ビルド | Gradle Kotlin DSL + Version Catalog | |

- **minSdk: 26（Android 8.0）**、compileSdk / targetSdk: 開発時点の最新安定版
- 必要な権限: `CAMERA` と `INTERNET`（写真はアプリ専用領域に保存するためストレージ権限は不要。バーコードと文字は端末内で読み取る。`INTERNET` は書籍DBを引くことと表紙の画像を取ることだけに使い、送るのは ISBN だけ）

> 代替案: カメラは `ActivityResultContracts.TakePicture`（端末標準カメラアプリ呼び出し）でも実装可能。実装は簡単になるが、端末ごとに撮影画面の操作が異なる・フロー復帰時の状態保持が煩雑になるため、CameraX を推奨する。

---

## 3. データ設計

### 3.1 管理項目

| 項目 | 物理名 | 型 | 必須 | 備考 |
|------|--------|----|------|------|
| ID | `id` | Long | ○ | 自動採番（主キー） |
| 種類 | `kind` | String | ○ | `BOOK`（書籍）／`OTHER`（その他）。既定は `OTHER`（3.12） |
| 商品名正式名称（書籍名） | `official_name` | String | ○ | 1〜200文字 |
| 商品名略称（著者） | `short_name` | String | | 0〜50文字 |
| メーカー名（出版社） | `maker` | String | | 0〜100文字 |
| 製造年月日（出版年月日） | `manufacture_date` | String? | | 年だけ・年月だけでもよい。`2019`・`2019-08`・`2019-08-15` の形で保存（3.12） |
| 入庫日 | `inbound_date` | LocalDate? | | 最終入庫日。DB は epochDay(Long) で保存 |
| 出庫日 | `outbound_date` | LocalDate? | | 最終出庫日。未出庫なら null |
| 数量 | `quantity` | Int | ○ | 0 以上の整数 |
| アドレス | `address` | String | | 倉庫内の位置（例: `A-01-03`） |
| 備考 | `note` | String | | 複数行、0〜1000文字 |
| 商品写真 | `photo_path` | String? | | アプリ専用領域内の相対パス |
| タグ | `tag_id` | Long? | | `tags.id`。1品物に1つ。タグなしは null（3.10） |
| バーコード | `barcode` | String | | 正規化した値（3.6 参照）。未設定は `""`。インデックスあり、一意制約なし |
| バーコード種別 | `barcode_format` | String | | `JAN` / `QR`。未設定は `""` |
| 作成日時 | `created_at` | Long | ○ | epochMillis（内部管理用） |
| 更新日時 | `updated_at` | Long | ○ | epochMillis（内部管理用） |

- 「入庫日」「出庫日」は**最後に入庫／出庫した日**を保持する（要件どおり）。
- 文字列項目は未入力時に null ではなく空文字 `""` で統一し、表示時は「—」とする（日付の null も同様）。
- バーコードは一意にしない。同じ商品を別のアドレスに分けて登録することがあるため。

### 3.2 Room エンティティ

```kotlin
@Entity(tableName = "items", indices = [Index("barcode")])
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "official_name") val officialName: String,
    @ColumnInfo(name = "short_name") val shortName: String = "",
    val maker: String = "",
    @ColumnInfo(name = "inbound_date") val inboundDate: LocalDate? = null,
    @ColumnInfo(name = "outbound_date") val outboundDate: LocalDate? = null,
    val quantity: Int = 0,
    val address: String = "",
    val note: String = "",
    @ColumnInfo(name = "photo_path") val photoPath: String? = null,
    val barcode: String = "",
    @ColumnInfo(name = "barcode_format") val barcodeFormat: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
```

`LocalDate` ⇔ `Long(epochDay)` の `TypeConverter` を用意する。

バーコード台帳（品物を削除しても覚えた名前を残すため、`items` とは別テーブルにする）:

```kotlin
@Entity(tableName = "barcode_master")
data class BarcodeMasterEntity(
    @PrimaryKey val barcode: String,                 // 正規化した値
    val format: String,                              // JAN / QR
    @ColumnInfo(name = "official_name") val officialName: String,
    @ColumnInfo(name = "short_name") val shortName: String = "",
    val maker: String = "",
    val source: String = "LOCAL",                    // 将来のネット検索（WEB）に備えて取得元を持つ
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
```

### 3.3 DAO

```kotlin
@Dao
interface ItemDao {
    @Query("SELECT * FROM items")
    fun observeAll(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE id = :id")
    fun observeById(id: Long): Flow<ItemEntity?>

    @Insert
    suspend fun insert(item: ItemEntity): Long

    @Update
    suspend fun update(item: ItemEntity): Int

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    // スキャン検索・重複の確認
    @Query("SELECT * FROM items WHERE barcode = :barcode")
    suspend fun findByBarcode(barcode: String): List<ItemEntity>

    // 入力候補（5.5）
    @Query("""SELECT maker FROM items WHERE maker != ''
              UNION SELECT maker FROM barcode_master WHERE maker != '' ORDER BY maker""")
    fun observeMakers(): Flow<List<String>>

    @Query("SELECT DISTINCT address FROM items WHERE address != '' ORDER BY address")
    fun observeAddresses(): Flow<List<String>>

    // 入庫：数量+1 と入庫日更新を1文で原子的に実行（連打・競合対策）
    @Query("""UPDATE items SET quantity = quantity + 1,
              inbound_date = :today, updated_at = :now WHERE id = :id""")
    suspend fun stockIn(id: Long, today: LocalDate, now: Long): Int

    // 出庫：数量が1以上のときのみ減算。更新件数0なら在庫不足
    @Query("""UPDATE items SET quantity = quantity - 1,
              outbound_date = :today, updated_at = :now
              WHERE id = :id AND quantity > 0""")
    suspend fun stockOut(id: Long, today: LocalDate, now: Long): Int
}

@Dao
interface BarcodeMasterDao {
    @Query("SELECT * FROM barcode_master WHERE barcode = :barcode")
    suspend fun find(barcode: String): BarcodeMasterEntity?

    @Upsert
    suspend fun upsert(entry: BarcodeMasterEntity)
}
```

品物の登録・編集で、バーコードが入っていれば同じトランザクションで `barcode_master` も更新する（そのバーコードの最新の正式名称・略称・メーカー名を覚える）。品物を削除しても台帳は残す。

### 3.4 写真の保存

| 項目 | 方針 |
|------|------|
| 保存先 | `context.filesDir/photos/{UUID}.jpg`（アプリ専用領域。他アプリから見えない） |
| 一時保存 | 撮影直後は `cacheDir/capture/{UUID}.jpg` に保存し、品物の保存確定時に `photos/` へ移動 |
| サイズ | 長辺 1920px に縮小、JPEG 品質 85（1枚あたり数百KB程度） |
| 向き | EXIF の回転情報を反映してから保存 |
| DB | `photos/{UUID}.jpg` の相対パスのみ保存 |
| 写真の差し替え | 編集で撮り直した場合、新しい写真を `photos/` に保存 → DB 更新成功後に旧ファイルを削除 |
| 品物削除時 | DB 削除成功後に写真ファイルも削除 |
| 後始末 | アプリ起動時に `cacheDir/capture/` の残骸と、DB に紐づかない `photos/` 内のファイルを削除 |

### 3.5 表示設定（DataStore）

| キー | 型 | 既定値 |
|------|----|--------|
| `sort_key` | enum（OFFICIAL_NAME / SHORT_NAME / MAKER / TAG / OUTBOUND_DATE / INBOUND_DATE） | OFFICIAL_NAME |
| `sort_ascending` | Boolean | true |
| `show_official_name` | Boolean | true |
| `show_short_name` | Boolean | true |
| `show_maker` | Boolean | true |
| `show_kind` | Boolean | true（書籍の札を出す） |
| `show_manufacture_date` | Boolean | false（あとから足した項目なので最初は表示しない） |
| `show_tag` | Boolean | true |
| `show_outbound_date` | Boolean | true |
| `show_inbound_date` | Boolean | true |

アプリを再起動しても前回のソート・表示設定を維持する。

### 3.6 バーコード

**読み取り対象**

| 種別 | ML Kit の形式 | 保存する値 |
|------|---------------|-----------|
| JAN | EAN-13、EAN-8、UPC-A | 数字のみ。UPC-A（12桁）は先頭に `0` を付けて13桁にそろえる |
| QR | QR_CODE | 読み取った文字列そのまま（前後の空白は除く。最大500文字） |

- 読み取る形式を上記だけに絞る（誤読を減らし、処理も速くなる）。
- JAN はチェックデジットを確認し、合わないものは捨てる。
- 連続した2フレームで同じ値が読めたときに確定する（誤読対策）。
- 手入力も受け付ける（ラベルがかすれて読めないときのため）。JAN は数字のみ・桁数とチェックデジットを確認。

**台帳による自動入力のルール**
- バーコードが入ったとき、台帳にそのバーコードがあれば、正式名称・略称・メーカー名のうち**空欄だけ**に台帳の値を入れる。入力済みの欄は書き換えない。
- 自動入力したら「登録済みの情報を入力しました」と表示する。入力済みの欄と台帳の値が違うときは、表示に「上書きする」を付ける。
- 自動入力した値はそのまま変更できる。保存した値で台帳を更新する。

### 3.7 バックアップファイル（F15・F16・F18）

```
whovt-backup-20261210-1530.zip        … 手動（F15）
whovt-autobackup-20261210-030000.zip  … 自動（F18）
├── manifest.json        形式の名前・版、作成日時、アプリの版、件数
├── items.json           品物（写真は photos/ のファイル名で参照）
├── barcode_master.json  バーコード台帳
├── settings.json        一覧の並べ替え・表示設定
├── tags.json            タグ（版 2 から）
│                        品物・台帳の kind・manufactureDate（版 3 から）
└── photos/*.jpg         商品写真（JPEG は圧縮せずに格納）
```

`manifest.json`：

```json
{
  "format": "whovt-backup",
  "formatVersion": 3,
  "createdAt": "2026-12-10T15:30:00+09:00",
  "appVersionCode": 1,
  "itemCount": 128,
  "barcodeMasterCount": 96,
  "photoCount": 120
}
```

- DB ファイルをそのまま複製せず、JSON で書き出す（DB の形が変わっても読めるようにするため）。日付は `yyyy-MM-dd`。
- 書き出しは DB の読み取りを1つのトランザクションで行い、途中の変更が混ざらないようにする。
- 暗号化はしない（初版）。社外のクラウドに置いてよい（決定）。

**復元の決まり**

| 決まり | 内容 |
|--------|------|
| 先に全部確かめる | ZIP を一時フォルダに展開し、形式・版・JSON を確かめてから置き換える。失敗したら今のデータには触らない |
| 新しすぎる形式は断る | `formatVersion` が今のアプリより新しいときは止めて「アプリを最新にしてから復元してください」と出す |
| まとめて置き換える | DB の削除と登録を1つのトランザクションで行う。写真は DB の置き換えが成功してから入れ替える |
| 足りない写真 | ZIP に写真がない品物は写真なしで復元し、件数を知らせる |
| 置き換える範囲 | 品物・バーコード台帳・一覧の設定。自動バックアップの設定は端末ごとなので置き換えない |
| 古い形式 | 版 2 以前の品物・台帳は種類「その他」・製造年月日なしで復元する。表示設定には種類の列を足す |

### 3.10 タグ（F19）

```kotlin
@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val builtin: Boolean = false,           // 最初から用意したタグ
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
)
```

| 決まり | 内容 |
|--------|------|
| 最初から用意するタグ | 小説・コミック・CD・DVD・プラモデル・雑誌（この順）。DB を作るとき・v1 から移行するときに入れる。**削除できない**（Q24） |
| 付け方 | 1つの品物に1つ（付けなくてもよい）（Q23） |
| 追加 | 1〜20文字。同じ名前は追加できない（全角・半角、大文字・小文字、ひらがな・カタカナの違いは同じとみなす）。並び順は末尾 |
| 削除 | 追加したタグだけ。使っている品物はタグなしに戻す（確認ダイアログで件数を出す） |
| ソート | タグの並び順（最初から用意したもの → 追加した順）。タグなしは昇順・降順とも末尾。同じタグの中は正式名称 → ID |
| 一覧の表示 | 2行目の先頭に小さな札で出す。表示設定で ON/OFF できる |
| DB の移行 | DB の版を 1 → 2 に上げる。`tags` テーブルと `items.tag_id`（インデックスあり）を足し、最初から用意するタグを入れる。外部キーは使わず、タグを削除するときに `items.tag_id` を null に戻す |
| バックアップ | 形式の版を 2 にし、`tags.json` を足す。`items.json` にはタグの名前を入れ、復元先では名前でタグを付け直す。版 1 のファイルも読める（タグなし・表示設定にタグを足す） |

### 3.11 検索条件（F20）

| 条件 | 指定のしかた | 一致のしかた |
|------|-------------|-------------|
| 商品名正式名称 | 文字＋「を含む」／「と一致」 | 部分一致／完全一致。全角・半角、大文字・小文字、ひらがな・カタカナの違いは区別しない |
| 商品名略称 | 同上 | 同上 |
| タグ | 指定なし／タグなし／各タグから1つ | タグなしはタグが付いていない品物 |
| 入庫日 | 開始日〜終了日（片方だけでも可） | 両端の日を含む。入庫日がない品物は、条件があると出ない |
| 出庫日 | 同上 | 同上 |

- 入力した条件はすべて満たす品物を出す（AND）。空の条件は使わない。
- 開始日が終了日より後のときは検索できない（エラーを出す）。
- スキャン検索（F13）の絞り込みとも AND で重ねる。
- 検索で見えなくなった行の選択は外す。
- 条件はアプリを閉じると消える（保存しない）。

### 3.12 種類と見出しの切り替え（F21）

種類が「書籍」の品物は、同じ欄を次の見出しで表示・入力する（保存する欄は同じ）。

| 欄 | その他 | 書籍 |
|----|--------|------|
| `official_name` | 商品名正式名称 | 書籍名 |
| `short_name` | 商品名略称 | 著者 |
| `maker` | メーカー名 | 出版社 |
| `manufacture_date` | 製造年月日 | 出版年月日 |

| 場所 | 見出し |
|------|--------|
| 登録・編集（SC-04）、詳細（SC-05）、写真から文字を拾う（SC-10）の入れる先、入力エラー | その品物の種類に合わせて切り替える |
| 一覧の行（製造年月日を表示するとき） | その他は「製造 2019/08」、書籍は「出版 2019/08」 |
| 検索（SC-13）、表示設定（SC-02）、並べ替え、CSV の列名 | **両方を併記**（例：「商品名正式名称／書籍名」） |

- 種類は登録・編集で「書籍／その他」から選ぶ。切り替えても入力した値はそのまま（見出しだけが変わる）。
- 一覧では、表示設定で「種類」が ON のとき、書籍の行に「書籍」の札を出す（その他は出さない）。
- 製造年月日は年だけ・年月だけでもよい（書籍DBの出版年月日は「2019.8」のように日がないことが多いため）。画面と CSV では、わかる所まで `yyyy/MM/dd`・`yyyy/MM`・`yyyy` で出す。日付の選択画面で選ぶと日まで入る。
- 検索では、種類（指定なし／書籍／その他）でも絞り込める。

### 3.13 書籍情報の取得（F22）

**ISBN の判定**

| 判定 | 内容 |
|------|------|
| ISBN | 13桁の JAN で、978 または 979 で始まり（9790 は楽譜なので除く）、チェックデジットが正しいもの |
| 書籍の2段目 | 191・192 で始まる13桁（分類と価格のコード）。読み取り画面では読み飛ばし、上段の ISBN を読む。登録画面に入ったときは「上段を読み取ってください」と出す |
| 手入力 | ハイフン付き（`978-4-08-882019-4`）や10桁の ISBN（最後が X も可）も受け付け、13桁に直す |

**入れ方**

1. バーコード台帳にあれば、台帳の値（種類・製造年月日を含む）を空欄に入れる（3.6 と同じ。書籍DBは引かない）。
2. 台帳になく ISBN なら、書籍DBを引く。調べている間はバーコード欄の下に「書籍情報を調べています…」と出す。
3. 見つかった値を**空欄だけ**に入れ、色を変えて示す。入力済みで違う値の欄があれば「上書きする」を出す（台帳と同じ）。
4. 書籍DBに表紙の画像があり、品物にまだ写真がなければ、画像を取って品物の写真にする（撮影した写真は置き換えない）。

| 書籍DBの項目 | 入れる欄 | 整え方 |
|-------------|---------|--------|
| 書籍名 | 商品名正式名称 | 「書籍名 巻数 サブタイトル」の順に並べる（例：「1Q84 BOOK2前編 (7月-9月) a novel」「鬼滅の刃 23 幸せの花」）。図書館の書き方「書籍名 : サブタイトル. 巻」は分けて並べ直す。「: hardcover」（装丁の説明）や「む-5-29」（文庫の番号）は付けない。書籍名がすでに巻数で終わっていれば重ねない。200文字まで |
| 著者 | 商品名略称 | 「姓, 名, 生年-」を、日本語は「姓名」、英字は「名 姓」にする。3人まで「、」でつなぎ、それ以上は「ほか」。50文字を超えるときは人数を減らす |
| 出版社 | メーカー名 | 100文字まで |
| 出版年月日 | 製造年月日 | 年・月・日のわかる所まで（例：「2019.8」「201908」→ 2019/08） |
| 表紙の画像 | 商品写真 | https の画像だけ、5MB まで。JPEG に直して保存する |

- ISBN なら、見つかったかどうかにかかわらず種類を「書籍」にする。
- 見つからないときは「書籍情報が見つかりませんでした。手で入力してください」、通信できないときは「書籍情報を取り出せませんでした。通信を確かめてください」と出す。
- 調べている間に別のバーコードを読んだら、前の結果は使わない。
- 保存すると、書籍の値（種類・出版年月日を含む）をバーコード台帳に入れる。次からは台帳から入る（表紙の画像は台帳に入れない）。
- 表紙の画像を写真にしたときは、入力から追加の左のボタンを「写真なしで保存」から「撮らずに保存」に変える（その画像で保存する）。「撮影して保存」で撮れば、撮った写真に置き換わる。

**書籍DB**

次の順に引き、**最初に見つかった書籍DBの値**を使う（書籍DBどうしで値を混ぜない）。

| 順 | 書籍DB | 呼び方 | 使う項目 |
|----|--------|--------|---------|
| 1 | openBD | `https://api.openbd.jp/v1/get?isbn={ISBN}`（JSON。見つからないときは `[null]`） | ONIX の書籍名・サブタイトル（Subtitle）・巻数（PartNumber）・著者（Contributor）、summary の出版社・出版年月（pubdate）・表紙（cover）。summary.volume は文庫の番号が入ることがあるので使わない |
| 2 | 国立国会図書館サーチ OpenSearch | `https://ndlsearch.ndl.go.jp/api/opensearch?isbn={ISBN}`（RSS 2.0） | 最初の、書籍名がある結果の dc:title・dcndl:volume・dc:creator・dc:publisher・dcterms:issued。表紙の画像はない |
| 3 | Google Books API（任意） | `https://www.googleapis.com/books/v1/volumes?q=isbn:{ISBN}&key={キー}` | title・subtitle・authors・publisher・publishedDate・imageLinks（いちばん大きい画像）。API キーを `local.properties` の `googleBooksApiKey` に書いたときだけ使う |

- どの書籍DBも、混んでいる（429・503）ときは1秒待って1回だけやり直す。通信できなかった書籍DBは飛ばして次を引く。すべて通信できなかったときだけ「取り出せませんでした」にする。
- 送るのは ISBN だけ。接続 5 秒・読み込み 10 秒で打ち切る。
- お知らせに出典を出す（例：「openBDから書籍情報を入力しました」「openBDから書籍情報と表紙の画像を入力しました」）。
- 国立国会図書館サーチの API は、**営利目的（一般企業の利用を含む）では利用申請が必要**（Q26）。
- Google Books API はキーなしでは使えない（2026-12-11 に確かめたところ、キーなしの呼び出しは上限 0 で断られた）。
- 2026-12-11 時点の openBD は、国立国会図書館の書誌をもとにした代替の内容で、表紙の画像（cover）は空、cover.openbd.jp も 404 だった。いまは表紙の画像はほぼ取れず、取れるのは Google Books を使うときになる（Q30）。
- 表紙の画像の著作権は出版社などにある。社内の在庫管理の写真として使い、外部に公開しない。

### 3.8 CSV（F17）

| 項目 | 内容 |
|------|------|
| 文字コード | UTF-8（BOM 付き。Excel で文字化けしないように） |
| 改行 | CRLF |
| 区切り・囲み | カンマ区切り。値は `"` で囲み、`"` は `""` にする |
| 列 | ID, 商品名正式名称／書籍名, 商品名略称／著者, メーカー名／出版社, 種類（書籍・その他）, 製造年月日／出版年月日, タグ, 入庫日, 出庫日, 数量, アドレス, 備考, バーコード, バーコード種別, 写真, 登録日時, 更新日時 |
| 製造年月日 | わかる所まで（`2019/08/15`・`2019/08`・`2019`） |
| 日付 | `yyyy/MM/dd`（日時は `yyyy/MM/dd HH:mm`）。未設定は空欄 |
| 写真 | 「あり」「なし」 |
| 並び | 商品名正式名称の順 |
| ファイル名 | `whovt-items-20261210-1530.csv` |

書き出すだけで、CSV からの読み込みはしない。

### 3.9 自動バックアップの設定（DataStore）

| キー | 型 | 既定値 | 内容 |
|------|----|--------|------|
| `backup_auto_enabled` | Boolean | false | 自動バックアップの ON/OFF |
| `backup_folder_uri` | String | なし | 保存先フォルダ（SAF のツリー URI。永続的な読み書きの許可を取る） |
| `backup_frequency` | enum（DAILY / WEEKLY / MONTHLY） | DAILY | 間隔 |
| `backup_time` | Int（0:00 からの分） | 180（3:00） | 実行する時刻 |
| `backup_days_of_week` | Set<String> | 月 | 毎週のときの曜日（複数可） |
| `backup_day_of_month` | Int（1〜31） | 1 | 毎月のときの日にち。その月にない日（31日など）は月末に行う |
| `backup_generations` | Int（1〜30） | 7 | 残す世代数 |
| `backup_last_manual_at` | Long | なし | 前回の手動バックアップ日時 |
| `backup_last_auto_at` / `backup_last_auto_ok` / `backup_last_auto_message` | Long / Boolean / String | なし | 前回の自動バックアップの結果 |

**動き**
- 次の予定日時を計算し、WorkManager の一回限りの仕事として登録する。実行後に次の予定を登録し直す。端末を再起動しても予定は残る。
- 実行の時刻は目安（端末の省電力のため数分〜数十分ずれることがある）。電池残量・空き容量が少ないときは後回しになる。
- 保存先フォルダに `whovt-autobackup-yyyyMMdd-HHmmss.zip` を作り、成功したら同じ名前の付け方のファイルを新しい順に数え、世代数を超えた古いものを消す。**手動のバックアップ（`whovt-backup-…`）は消さない。**
- 失敗したら1回だけ再試行し、それでも失敗したら結果を記録して次の予定を登録する。結果は SC-11 に表示する。
- 保存先フォルダに書けなくなった（削除された・許可が外れた）ときは失敗として記録し、SC-11 でフォルダの選び直しを促す。

---

## 4. アーキテクチャ

### 4.1 レイヤー構成

```mermaid
flowchart TB
  subgraph UI層
    S1[ItemListScreen] --> VM1[ItemListViewModel]
    S2[CameraScreen] --> VM2[AddItemViewModel]
    S3[ItemFormScreen] --> VM2
    S4[ItemDetailDialog] --> VM3[ItemDetailViewModel]
    S5[ItemFormScreen 編集モード] --> VM4[EditItemViewModel]
    S6[CameraScreen 撮り直し] --> VM4
    S7[ScanScreen] --> VM5[ScanViewModel]
    S8[TextPickerScreen] --> VM2
    S8 --> VM4
  end
  subgraph Data層
    R1[ItemRepository]
    R2[PhotoStorage]
    R3[ListSettingsRepository]
    R4[BarcodeRepository]
    BA[BarcodeAnalyzer ML Kit]
    TR[ProductTextRecognizer ML Kit]
  end
  VM1 --> R1
  VM1 --> R3
  VM2 --> R1
  VM2 --> R2
  VM3 --> R1
  VM3 --> R2
  VM4 --> R1
  VM4 --> R2
  VM2 --> R4
  VM4 --> R4
  VM5 --> BA
  VM2 --> BA
  VM2 --> TR
  VM4 --> TR
  R4 --> DB2[(Room: barcode_master)]
  R1 --> DB[(Room: items)]
  R2 --> FS[(filesDir/photos)]
  R3 --> DS[(DataStore)]
```

- `AddItemViewModel` は追加フロー用ネストグラフ（`add_item`）にスコープし、撮影画面と入力画面で同じ「下書き（ItemDraft）」を共有する。
- `EditItemViewModel` は編集フロー用ネストグラフ（`edit_item/{id}`）にスコープし、既存データを読み込んだ下書きを入力画面と撮影画面（撮り直し）で共有する。
- 入力フォームの UI（`ItemForm`）は追加と編集で共通部品とし、ViewModel だけを分ける。
- `ScanScreen` は読み取った値（正規化済み）を呼び出し元に返すだけの画面とし、入力フォームと一覧（スキャン検索）の両方から使う。結果は Navigation の `SavedStateHandle`（前の画面のエントリ）で受け渡す。
- `BarcodeAnalyzer` は ML Kit の呼び出しと正規化・チェックデジット確認をまとめたクラス。ライブ映像（`ImageAnalysis`）と撮影済みの静止画の両方を扱う。
- `TextPickerScreen`（SC-10）は追加・編集それぞれのネストグラフの中に置き、同じ下書きを直接書き換える（結果の受け渡しが要らない）。
- `ProductTextRecognizer` は ML Kit の文字認識を包むクラス。写真ファイルを受け取り、行ごとの文字と位置（画像上の座標）を返す。
- 画面回転・プロセス再生成に備え、選択行IDや下書きは `SavedStateHandle` に保持する。

### 4.2 パッケージ構成（案）

```
app/src/main/java/<package>/
├── MainActivity.kt
├── WarehouseApp.kt               // @HiltAndroidApp
├── navigation/AppNavHost.kt
├── data/
│   ├── db/  (AppDatabase, ItemDao, ItemEntity, BarcodeMasterDao, BarcodeMasterEntity, Converters)
│   ├── barcode/ (BarcodeAnalyzer, BarcodeNormalizer, BarcodeRepository)
│   ├── ocr/  (ProductTextRecognizer)
│   ├── backup/ (BackupManager, CsvExporter, BackupSettingsRepository, AutoBackupScheduler, AutoBackupWorker, BackupSchedule)
│   ├── photo/PhotoStorage.kt
│   ├── settings/ListSettingsRepository.kt
│   └── ItemRepository.kt
├── domain/model/ (Item, SortKey, ListSettings, ItemDraft, ScannedCode, RecognizedLine)
├── ui/
│   ├── list/   (ItemListScreen, ItemListViewModel, ItemRow, DisplaySettingsSheet)
│   ├── add/    (CameraScreen, ItemFormScreen, AddItemViewModel)
│   ├── form/   (ItemForm ※追加・編集共通の入力部品)
│   ├── edit/   (EditItemViewModel)
│   ├── detail/ (ItemDetailDialog, ItemDetailViewModel, DeleteConfirmDialog)
│   ├── scan/   (ScanScreen, ScanViewModel)
│   ├── textpick/ (TextPickerScreen, TextBoxOverlay)
│   ├── data/   (DataManagementScreen, DataManagementViewModel)
│   └── theme/
└── di/AppModule.kt
```

---

## 5. 画面設計

### 5.1 画面一覧・遷移

| ID | 画面 | 種別 |
|----|------|------|
| SC-01 | 品物一覧 | 画面（起動画面） |
| SC-02 | 表示設定 | ボトムシート |
| SC-03 | 撮影 | 画面 |
| SC-04 | 品物登録・編集（入力フォーム） | 画面（追加・編集で共通） |
| SC-05 | 詳細 | ダイアログ |
| SC-06 | 写真拡大 | 全画面ダイアログ（任意機能） |
| SC-07 | 削除確認 | ダイアログ |
| SC-08 | バーコードスキャン | 画面（入力フォーム・一覧の両方から使う） |
| SC-09 | 未登録の確認 | ダイアログ（スキャン検索で見つからなかったとき） |
| SC-10 | 写真から文字を拾う | 画面（入力フォームから開く。撮影から追加・編集のときだけ） |
| SC-13 | 検索 | ボトムシート（一覧のアプリバーの虫眼鏡から開く） |
| SC-12 | タグの管理 | 画面（一覧の「︙」と、入力フォームの「タグを編集」から開く） |
| SC-11 | データの管理 | 画面（一覧のアプリバーの「︙」から開く。バックアップ・復元・CSV・自動バックアップ） |

```mermaid
flowchart LR
  L[SC-01 一覧] -- 表示設定アイコン --> ST[SC-02 表示設定]
  L -- 追加: 撮影から --> C1[SC-03 撮影]
  C1 -- 撮影確定 --> F1[SC-04 入力]
  F1 -- 保存 --> L
  L -- 追加: 入力から --> F2[SC-04 入力]
  F2 -- 撮影して保存 --> C2[SC-03 撮影]
  C2 -- 撮影確定=保存 --> L
  L -- 行選択+詳細 --> D[SC-05 詳細]
  D -- 閉じる --> L
  D -- 写真タップ --> Z[SC-06 写真拡大]
  D -- 編集 --> E[SC-04 編集]
  E -- 撮り直す --> C3[SC-03 撮影]
  C3 -- この写真を使う --> E
  E -- 保存 / 戻る --> D
  D -- 削除 --> X[SC-07 削除確認]
  X -- 削除する --> L
  X -- キャンセル --> D
  L -- スキャン --> B1[SC-08 スキャン]
  B1 -- 1件 --> D
  B1 -- 複数件 --> L
  B1 -- 0件 --> N[SC-09 未登録の確認]
  N -- 新しく登録 --> F3[SC-04 入力 バーコード入り]
  F3 -- 撮影して保存 --> C2
  F1 -- バーコード読取 --> B2[SC-08 スキャン]
  B2 -- 値を返す --> F1
  F1 -- 写真から文字を拾う --> TP[SC-10 文字を拾う]
  TP -- 完了 --> F1
  E -- 写真から文字を拾う --> TP2[SC-10 文字を拾う]
  TP2 -- 完了 --> E
  L -- 虫眼鏡 --> SR[SC-13 検索]
  SR -- 検索 --> L
  L -- ︙ タグの管理 --> TG[SC-12 タグの管理]
  F1 -- タグを編集 --> TG
  L -- ︙ データの管理 --> DM[SC-11 データの管理]
  DM -- 戻る --> L
```

### 5.2 SC-01 品物一覧

```
┌──────────────────────────────────────┐
│ 在庫一覧               [⇅ソート] [⚙表示] │  ← TopAppBar
├──────────────────────────────────────┤
│ ☐ ステンレスボルト M6×20 六角         │
│    SUSボルトM6 | 山田製作所           │
│    入庫 2026/12/01  出庫 2026/12/08   │
├──────────────────────────────────────┤
│ ☑ ナイロンナット M6                   │  ← 選択中（背景も強調）
│    ナイロンN | 佐藤工業                │
│    入庫 2026/11/20  出庫 —            │
├──────────────────────────────────────┤
│ ☐ ...                                │
│                                      │
│                              [ + ]   │  ← FAB（追加）
├──────────────────────────────────────┤
│   [ ▥ スキャン ]      [ 詳細 ]         │  ← 下部固定ボタン
└──────────────────────────────────────┘

（スキャン検索で複数件見つかったとき）
├──────────────────────────────────────┤
│ [バーコード 4901234567894 で絞り込み中 ✕] │  ← 絞り込みチップ
│ ☐ ナイロンナット M6（A-01-04）         │
│ ☐ ナイロンナット M6（C-02-01）         │
└──────────────────────────────────────┘
```

**行の表示**
- 表示 ON の項目のみを表示する。OFF の項目は行から詰めて非表示。
- 長い文字列は1行で省略（…）表示。
- 日付は `yyyy/MM/dd`、未設定は「—」。

**選択（チェックボックス）**
- 見た目はチェックボックスだが、動作は単一選択。
- 未選択の行をタップ → その行を選択し、以前の選択は解除。
- 選択中の行のチェックをタップ → 選択解除（未選択状態に戻れるようにする）。
- 行本体のタップでも同じ選択動作とする（チェックボックスは小さく押しにくいため）。
- 状態は ViewModel の `selectedItemId: Long?` 1つで管理するため、複数選択は構造上発生しない。

**「詳細」ボタン**
- 未選択時は無効（グレーアウト）。選択時のみ有効。
- 押下で SC-05 詳細ダイアログを開く。

**ソート（⇅ メニュー）**
- 項目: 商品名正式名称 / 商品名略称 / メーカー名 / 出庫日 / 入庫日
- 現在のソート項目を選ぶと昇順⇔降順を切替。別項目を選ぶとその項目の昇順。
- 現在のソート項目と方向（▲▼）をメニュー上に表示。
- 文字列は `java.text.Collator(Locale.JAPANESE)` で比較（ひらがな/カタカナ/英数の並びを自然にするため）。
- 日付が未設定（null）の行は、昇順・降順とも末尾に配置。
- 同値の場合は商品名正式名称 → ID の順で二次ソート（並びを安定させる）。
- データ件数は数千件程度を想定し、ソートは ViewModel 内（メモリ上）で行う。

**追加（FAB）**
- タップで2択メニューを表示: 「📷 撮影から追加」（F1）/「✏ 入力から追加」（F2）

**スキャン検索（F13）**
- 下部の「スキャン」ボタンで SC-08 を開き、読み取った値で `items.barcode` を検索する。入出庫のたびに使うため、詳細ボタンと並べて画面下部に置く。
- 結果による動き:

| 件数 | 動き |
|------|------|
| 1件 | その行を選択して画面内にスクロールし、詳細ダイアログ（SC-05）を開く。すぐ入庫・出庫できる |
| 複数件 | 一致した行だけに絞り込んで一覧に表示する（上の図）。行を選んで「詳細」。チップの ✕ で絞り込みを解除 |
| 0件 | SC-09「このバーコードの品物は登録されていません。新しく登録しますか？」を表示。「新しく登録」で入力から追加（F2）のフォームを、バーコード入りで開く |

- 複数件のときは、同じ品物を別アドレスに置いている場合を見分けられるよう、行にアドレスも添えて表示する。
- 絞り込み中もソートは効く。絞り込みはアプリを閉じると解除する（保存しない）。

### 5.3 SC-02 表示設定（ボトムシート）

```
┌──────────────────────────────┐
│ 一覧に表示する項目            │
│  [✓] 商品名正式名称／書籍名    │
│  [✓] 商品名略称／著者          │
│  [✓] メーカー名／出版社        │
│  [✓] 種類                     │
│  [ ] 製造年月日／出版年月日     │
│  [✓] タグ                     │
│  [ ] 出庫日                   │
│  [✓] 入庫日                   │
└──────────────────────────────┘
```

- 変更は即時に一覧へ反映し、DataStore に保存。
- 最低1項目は表示 ON とする（最後の1つは OFF にできない）。
- 項目名は、書籍のときの見出しも併記する（3.12）。項目が多いのでシートはスクロールできる。

### 5.4 SC-03 撮影

```
┌──────────────────────────────┐
│ ←                            │
│                              │
│      （カメラプレビュー）       │
│                              │
│            ( ◉ )             │  ← シャッター
└──────────────────────────────┘
      ↓ 撮影後
┌──────────────────────────────┐
│      （撮影した写真）           │
│  [ 撮り直す ]  [ この写真を使う ] │
└──────────────────────────────┘
```

- 初回はカメラ権限を要求。拒否された場合は説明と「設定を開く」ボタンを表示。
- 撮影後は確認画面を挟み、「撮り直す」「この写真を使う」を選べる。
- フラッシュ ON/OFF/AUTO 切替（倉庫内は暗所が多いため）。
- 「この写真を使う」押下後の動作はフローにより異なる（6章参照）。
- 撮影から追加（F1）では、撮った写真に JAN・QR が写っていれば読み取り、バーコード欄に入れる（3.6 の自動入力も行う）。複数写っていたら入力フォームで候補から選ぶ。読めなくてもエラーにはしない。

### 5.4.1 SC-08 バーコードスキャン

```
┌──────────────────────────────┐
│ ← バーコードを読み取る    [🔦] │
│                              │
│      （カメラプレビュー）       │
│     ┌──────────────┐         │
│     │   読み取り枠   │         │
│     └──────────────┘         │
│  JAN・QR をかざしてください     │
│                              │
│        [ 番号を手入力 ]         │
└──────────────────────────────┘
```

- シャッターはなく、枠の中にコードが入ると自動で読み取る（3.6 の確定条件）。
- 読み取ったら短く振動して前の画面に戻る。
- ライト（トーチ）の ON/OFF を切り替えられる（倉庫内の暗所・反射対策）。
- 「番号を手入力」で入力ダイアログを開く（ラベルが読めないとき用）。
- カメラ権限の扱いは SC-03 と同じ。

### 5.5 SC-04 品物登録（入力フォーム）

```
┌──────────────────────────────┐
│ ← 品物登録 / 品物編集          │
├──────────────────────────────┤
│ [写真サムネイル] ※F1・編集時    │
│ [写真から文字を拾う]（F1・編集時） │
│ （編集時）[写真を撮り直す]       │
│ バーコード  [4901234567894 ][▥][✕]│
│ 種類         (書籍)(その他)     │
│ 商品名正式名称 *  [          ] │ ← 書籍なら「書籍名」
│ 商品名略称        [          ] │ ← 書籍なら「著者」
│ メーカー名        [          ] │ ← 書籍なら「出版社」
│ 製造年月日        [—        📅]│ ← 書籍なら「出版年月日」
│ タグ        (小説)(コミック)…    │
│ アドレス          [          ] │
│ 入庫日            [2026/12/10📅]│
│ 出庫日            [—        📅]│
│ 数量              [ - ] 1 [ + ] │
│ 備考              [          ] │
│                   [          ] │
├──────────────────────────────┤
│ F1・編集: [ 保存 ]             │
│ F2: [写真なしで保存][撮影して保存]│
└──────────────────────────────┘
```

- 初期値
  - 追加（F1・F2 共通）: 入庫日 = 当日、数量 = 1、その他は空。いずれも変更可能。
  - 編集（F10）: 登録済みの値。
- 日付は DatePicker で選択、クリアも可能。
- 数量は数値キーボード入力 + −/＋ ボタン。0 以上の整数のみ。
- バリデーション: 商品名正式名称（書籍は書籍名）が空なら保存不可（エラー表示）。
- **種類（F21）**: 「書籍／その他」から選ぶ。追加の初期値は「その他」。書籍にすると見出しが変わる（3.12）。
- **ISBN（F22）**: 読み取った・入力したバーコードが ISBN なら、種類を書籍にし、台帳になければ書籍DBから空欄に入れる（3.13）。
- **入力候補**: メーカー名・アドレスは、登録済みの値から入力候補を欄のすぐ下に表示する（入力負荷の軽減・表記ゆれの防止）。
  - 1文字以上入力すると、入力した文字を含む値を最大5件表示する。前方一致を先に並べ、入力と同じ値は出さない。
  - 全角・半角、大文字・小文字、ひらがな・カタカナの違いは区別しない（例: 「ａ－０１」で「A-01-03」が出る）。
  - 候補をタップするとその値が入る。欄からフォーカスが外れると候補を閉じる。
  - メーカー名の候補には、削除した品物の分もバーコード台帳から含める。
- 入力途中で戻る操作をした場合は「入力内容を破棄しますか？」を確認（編集時は変更がある場合のみ）。
- 編集時のみ「写真を撮り直す」ボタンを表示。撮影画面（SC-03）で撮影 →「この写真を使う」でフォームに戻り、サムネイルが新しい写真に替わる。写真の差し替えは「保存」を押した時点で確定する（保存せずに戻れば元の写真のまま）。
- 編集で数量・入庫日・出庫日を直接修正できる（入出庫の打ち間違いの訂正用）。
- **バーコード欄（F12）**: 読み取った値で下の名前欄が埋まるため、フォームの先頭（写真の下）に置く。▥ で SC-08 を開いて読み取る。✕ で消す。直接入力も可。値が入ると 3.6 のルールで台帳から自動入力する。
- **写真なしで保存（F2）**: 入力から追加では「撮影して保存」の横に「写真なしで保存」を置き、撮影せずに保存できる。写真なしの品物は、詳細で「写真なし」と表示し、編集で「写真を撮る」から写真を足せる（編集で写真がないときは「写真を撮り直す」の代わりに「写真を撮る」を出す）。
- **写真から文字を拾う（F14）**: 写真があるとき（撮影から追加・編集）だけボタンを表示し、SC-10 を開く。入力から追加（F2）は写真を最後に撮るため表示しない。正式名称が空のときはボタンを目立たせる（強調色）。
- 追加時、同じバーコードの品物がすでにあれば「このバーコードの品物が N 件登録されています」と表示し、「既存の品物を開く」を選べる（二重登録の防止。別アドレスに置くならそのまま登録してよい）。

### 5.5.1 SC-10 写真から文字を拾う

```
┌──────────────────────────────┐
│ ← 写真から文字を拾う             │
│ ┌──────────────────────────┐ │
│ │ [日本精機]                 │ │ ← 読み取った文字を行ごとに枠で表示
│ │   [①ボールベアリング]       │ │ ← 選んだ枠は色が変わり、選んだ順の番号が付く
│ │   [②6202ZZ]               │ │
│ │ [内径15mm 外径35mm]        │ │
│ └──────────────────────────┘ │
│ 選んだ文字 [ボールベアリング 6202ZZ ]│ ← つないだ結果。直接直せる
│ [正式名称に入れる][略称に][メーカーに]│
│ [選択をやめる]          [ 完了 ] │
└──────────────────────────────┘
```

- 開くと、写真の文字を端末内で読み取る（読み取り中は進行中の表示）。同じ写真なら2回目は読み直さない。
- 読み取った文字を**行ごと**に枠で写真の上に重ねる。写真は拡大・移動できる（小さい文字の枠を押しやすくするため）。
- 枠をタップすると選択。もう一度タップで選択解除。**複数選ぶと、選んだ順に半角スペースでつなぐ**（商品名と型番が別の行にあることが多いため）。
- 「選んだ文字」欄でつないだ結果を確認・修正できる（読み間違いの直し用）。
- 「正式名称に入れる」「略称に入れる」「メーカー名に入れる」で下書きの欄に入れ、選択を解除する。続けて別の欄の文字を選べる。
  - 入れる先の欄に文字があるときは「置き換える／後ろに足す／やめる」を聞く。
  - 入れたら「正式名称に入れました」と短く表示する。
- 「完了」または戻るで入力フォームに戻る。入れた内容はフォームに反映済み。
- 文字が1つも見つからないときは「文字が見つかりませんでした。明るい場所で、文字が大きく写るように撮り直してください」と表示する（編集時は「写真を撮り直す」へ進める）。
- 写真は回転補正した保存用の画像を使う（枠の位置がずれないように）。

### 5.6 SC-05 詳細ダイアログ

```
┌──────────────────────────────┐
│ 詳細                          │
│ ┌──────────────────────────┐ │
│ │      （商品写真）           │ │  ← タップで拡大
│ └──────────────────────────┘ │
│ 種類            その他          │
│ 商品名正式名称  ステンレスボルト… │ ← 書籍なら「書籍名」
│ 商品名略称      SUSボルトM6     │ ← 書籍なら「著者」
│ メーカー名      山田製作所       │ ← 書籍なら「出版社」
│ 製造年月日      —               │ ← 書籍なら「出版年月日」
│ タグ            —               │
│ アドレス        A-01-03         │
│ 入庫日          2026/12/01      │
│ 出庫日          2026/12/08      │
│ 数量            12              │
│ 備考            ……              │
│ バーコード      4901234567894    │
├──────────────────────────────┤
│ [  入庫  ]        [  出庫  ]   │
│ [編集] [削除]        [閉じる]   │
└──────────────────────────────┘
```

- 写真がない場合は「写真なし」のプレースホルダを表示。
- 見出しは品物の種類に合わせて切り替える（3.12）。
- 内容が長い場合はダイアログ内をスクロール（ボタン行は固定）。
- 表示は `observeById(id)` の Flow を購読し、入庫・出庫の結果を即座に反映する。
- **入庫**: 数量 +1、入庫日 = 当日。完了時に「入庫しました（数量: 13）」をダイアログ内に短く表示。
- **出庫**: 数量 −1、出庫日 = 当日。数量が 0 のときは「出庫」ボタンを無効化。
- 処理中はボタンを無効化し、連打による二重更新を防ぐ（DB 側も1文の UPDATE で原子的に処理）。
- **編集**: SC-04 を編集モードで開く。保存またはキャンセルで詳細ダイアログに戻り、更新後の内容を表示する。
- **削除**: SC-07 削除確認ダイアログを表示する。誤操作防止のため「削除」ボタンは赤系の色とし、「入庫」「出庫」から離して配置する。
- 「閉じる」またはダイアログ外タップ / 戻るキーで一覧へ戻る。一覧の選択状態は維持する。

### 5.7 SC-07 削除確認ダイアログ

```
┌──────────────────────────────┐
│ 削除の確認                     │
│ 「ステンレスボルト M6×20 六角」 │
│ を削除しますか？               │
│ 写真も削除され、元に戻せません。 │
│          [キャンセル] [削除する] │
└──────────────────────────────┘
```

- 「削除する」で品物と写真を削除し、詳細ダイアログを閉じて一覧へ戻る。一覧の選択は解除する。
- 削除後に「削除しました」をスナックバーで表示する。

### 5.10 SC-13 検索

```
┌──────────────────────────────┐
│ 検索                          │
│ 入力した条件をすべて満たす品物を表示します │
│ 商品名正式名称／書籍名 [ナット][✕]│
│ (を含む)(と一致)                │
│ 商品名略称／著者 [          ]   │
│ (を含む)(と一致)                │
│ タグ (指定なし)(タグなし)(小説)…  │
│ 種類 (指定なし)(書籍)(その他)     │
│ 入庫日 [📅 開始日] 〜 [📅 終了日] │
│ 出庫日 [📅 開始日] 〜 [📅 終了日] │
├──────────────────────────────┤
│ [条件をクリア]      [ 検索 ]    │ ← 常に見える位置に固定
└──────────────────────────────┘
```

- 一覧のアプリバーに虫眼鏡を足し、ボトムシートを最初から全体に開く。
- 検索中は一覧の上に「検索中：正式名称「ナット」を含む・タグ「コミック」（N件）」を出す。押すと条件を直せ、✕ で解除する。
- 条件に合う品物がないときは「条件に合う品物はありません」と出す。
- 名前の条件の見出しは、書籍のときの見出しも併記する（3.12）。名前の条件は、種類にかかわらず同じ欄（正式名称・略称）を探す。

### 5.9 SC-12 タグの管理

```
┌──────────────────────────────┐
│ ← タグの管理                   │
├──────────────────────────────┤
│ [新しいタグ        ] [追加]     │
│ 小説          12件  🔒        │
│ コミック       30件  🔒        │
│ …                            │
│ ボードゲーム    2件  [🗑]       │
└──────────────────────────────┘
```

- タグごとに使っている品物の数を出す。最初から用意したタグは鍵の印で、削除ボタンは出さない。
- 削除するときは「このタグの品物 N件はタグなしになります」と確認する。

**入力フォーム（SC-04）でのタグ**
- メーカー名の下に「タグ」を置き、すべてのタグをチップで並べる（手袋でも押せる 48dp 以上）。1つだけ選べ、選んだチップをもう一度押すとタグなしに戻る。
- 末尾の「タグを編集」で SC-12 を開く。
- 詳細ダイアログ（SC-05）にも「タグ」を出す。

### 5.8 SC-11 データの管理

```
┌──────────────────────────────┐
│ ← データの管理                 │
├──────────────────────────────┤
│ 品物 128件・写真 120枚          │
│ ─ バックアップ ─               │
│ 前回 2026/12/01 15:30          │
│ [ バックアップを作る ]          │
│ [ バックアップから復元 ]        │
│ ─ Excel 用の一覧 ─             │
│ [ CSV を書き出す ]             │
│ ─ 自動バックアップ ─      [ON] │
│ 保存先  Drive/倉庫バックアップ [変更]│
│ 間隔  (毎日)(毎週)(毎月)        │
│ 曜日  [月][火][水][木][金][土][日]│ ← 毎週のとき
│ 日にち [ 1 ▼]                  │ ← 毎月のとき
│ 時刻  [03:00]                  │
│ 残す世代 [-] 7 [+]             │
│ 次回 2026/12/11 03:00          │
│ 前回 2026/12/10 03:02 成功      │
│ [ 今すぐ実行 ]                 │
└──────────────────────────────┘
```

- 一覧のアプリバーに「︙」（その他）を足し、「データの管理」を置く。
- **バックアップを作る**：Android の保存画面（`ACTION_CREATE_DOCUMENT`）を開き、`whovt-backup-yyyyMMdd-HHmm.zip` を保存する。処理中は進行中の表示を出し、他の操作はできないようにする。終わったら「品物 N件・写真 M枚をバックアップしました」。
- **バックアップから復元**：ファイルを選ぶ画面（`ACTION_OPEN_DOCUMENT`）を開き、選んだファイルの `manifest.json` を読んで確認ダイアログを出す（作成日時・件数・「今のデータ（品物 N件）はすべて置き換わります」）。「復元する」で 3.7 の決まりに従って置き換え、「品物 N件を復元しました」。写真が足りなかったときはその件数も出す。
- **CSV を書き出す**：保存画面で `whovt-items-yyyyMMdd-HHmm.csv` を保存する。
- **自動バックアップ**：
  - ON にするとき保存先フォルダが未設定なら、フォルダを選ぶ画面（`ACTION_OPEN_DOCUMENT_TREE`）を開く。選んだフォルダには永続的な読み書きの許可を取る。
  - 間隔（毎日・毎週・毎月）、毎週なら曜日（複数可、1つ以上）、毎月なら日にち（1〜31。31 を選ぶと月末）、時刻、残す世代数（1〜30）を設定する。
  - 次回の予定日時と、前回の結果（日時・成功／失敗・失敗の理由）を表示する。
  - 「今すぐ実行」で、予定とは別にすぐ1回バックアップする（世代管理の対象）。
- 保存先には Google ドライブも選べる。ただし、選べるかどうか・書けるかどうかは各クラウドアプリの対応による。選んだときに書き込めるか確かめ、書けなければ知らせる。

---

## 6. 処理フロー

### 6.1 F1: 写真先行の追加

```mermaid
sequenceDiagram
  actor U as ユーザー
  participant L as 一覧
  participant C as 撮影
  participant F as 入力
  participant VM as AddItemViewModel
  participant P as PhotoStorage
  participant R as ItemRepository
  U->>L: FAB → 撮影から追加
  L->>C: 遷移
  U->>C: 撮影 → この写真を使う
  C->>P: cache/capture に保存
  C->>VM: draft.photo = 一時ファイル, 入庫日=当日, 数量=1
  VM->>F: 遷移（初期値入りフォーム）
  U->>F: 項目入力 → 保存
  F->>VM: save()
  VM->>P: 一時ファイルを photos/ へ移動
  VM->>R: insert(item)
  VM->>L: 一覧へ戻る（新規行を選択状態にする）
```

### 6.2 F2: 入力先行の追加

```mermaid
sequenceDiagram
  actor U as ユーザー
  participant L as 一覧
  participant F as 入力
  participant C as 撮影
  participant VM as AddItemViewModel
  participant P as PhotoStorage
  participant R as ItemRepository
  U->>L: FAB → 入力から追加
  L->>VM: 下書き作成（入庫日=当日, 数量=1）
  VM->>F: 遷移（初期値入りフォーム）
  U->>F: 項目入力 → 撮影して保存
  F->>VM: バリデーション OK
  VM->>C: 遷移
  U->>C: 撮影 → この写真を使う
  C->>P: photos/ に保存
  C->>VM: save()
  VM->>R: insert(item)
  VM->>L: 一覧へ戻る（新規行を選択状態にする）
```

- 撮影画面で「戻る」を押した場合は入力フォームに戻る（入力内容は保持）。
- 「写真なしで保存」を押した場合は、撮影画面に進まず、その場でバリデーション → `insert(item)`（写真なし）→ 一覧へ戻る。
- 保存は DB 登録が成功した時点で確定。DB 登録に失敗した場合は移動済み写真を削除する。

### 6.3 F8/F9: 入庫・出庫

```
入庫: UPDATE items SET quantity = quantity + 1, inbound_date = 今日 WHERE id = ?
出庫: UPDATE items SET quantity = quantity - 1, outbound_date = 今日 WHERE id = ? AND quantity > 0
      → 更新件数 0 の場合「在庫がありません」を表示
```

「今日」は端末のタイムゾーンでの `LocalDate.now()`。

### 6.4 F10: 編集

```mermaid
sequenceDiagram
  actor U as ユーザー
  participant D as 詳細
  participant F as 入力(編集)
  participant C as 撮影
  participant VM as EditItemViewModel
  participant P as PhotoStorage
  participant R as ItemRepository
  U->>D: 編集
  D->>VM: id を渡して既存データを下書きに読込
  VM->>F: 遷移（登録済みの値入りフォーム）
  opt 写真を撮り直す
    U->>F: 写真を撮り直す
    F->>C: 遷移
    U->>C: 撮影 → この写真を使う
    C->>P: cache/capture に保存
    C->>VM: draft.photoTempPath を設定
    VM->>F: 戻る（新しいサムネイル表示）
  end
  U->>F: 項目修正 → 保存
  F->>VM: save()
  VM->>P: 新写真があれば photos/ へ移動
  VM->>R: update(item)
  VM->>P: 新写真があれば旧写真を削除
  VM->>D: 詳細ダイアログへ戻る
```

- DB 更新に失敗した場合は、移動済みの新しい写真を削除し、旧写真はそのまま残す。
- バーコードが入っていれば、`update(item)` と同じトランザクションで台帳も更新する（追加時の `insert` も同様）。

### 6.5 F11: 削除

```
1. 詳細ダイアログで「削除」→ 削除確認ダイアログ
2. 「削除する」→ DELETE FROM items WHERE id = ?
3. 削除成功後に写真ファイルを削除（ファイル削除に失敗しても DB 削除は確定とし、残ったファイルは次回起動時の掃除で削除する）
4. 詳細ダイアログを閉じ、選択を解除して一覧へ戻る
```

- バーコード台帳は消さない（同じ商品をまた登録するときに名前を自動入力できるように）。

### 6.6 F12: バーコード入力（入力フォーム）

```mermaid
sequenceDiagram
  actor U as ユーザー
  participant F as 入力
  participant S as スキャン(SC-08)
  participant VM as Add/EditItemViewModel
  participant B as BarcodeRepository
  participant R as ItemRepository
  participant DB as 書籍DB
  U->>F: バーコード欄の ▥
  F->>S: 遷移
  U->>S: コードをかざす
  S->>F: 正規化した値を返す
  F->>VM: onBarcode(code)
  VM->>B: find(code)
  B-->>VM: 台帳の値（あれば）
  VM->>F: 空欄だけ自動入力＋通知
  opt 台帳になく ISBN のとき（3.13）
    VM->>F: 種類＝書籍、「書籍情報を調べています…」
    VM->>DB: lookup(ISBN)
    DB-->>VM: 書籍名・著者・出版社・出版年月日
    VM->>F: 空欄だけ自動入力＋出典つきの通知
  end
  VM->>R: findByBarcode(code)（追加時のみ）
  R-->>VM: 既存の品物
  VM->>F: 既存があれば「N件登録されています」
```

### 6.7 F14: 写真から文字を拾う

```mermaid
sequenceDiagram
  actor U as ユーザー
  participant F as 入力
  participant T as 文字を拾う(SC-10)
  participant VM as Add/EditItemViewModel
  participant TR as ProductTextRecognizer
  U->>F: 写真から文字を拾う
  F->>T: 遷移
  T->>VM: 読み取り要求（写真のパス）
  VM->>TR: recognize(写真)
  TR-->>VM: 行ごとの文字と位置
  VM->>T: 枠を表示
  U->>T: 枠を選ぶ → 正式名称に入れる
  T->>VM: draft.officialName を更新
  U->>T: 完了
  T->>F: 戻る（入れた内容を表示）
```

- 読み取り結果は写真のパスと一緒に ViewModel に持ち、同じ写真なら再利用する。写真を撮り直したら捨てる。

### 6.8 F13: スキャン検索

```mermaid
sequenceDiagram
  actor U as ユーザー
  participant L as 一覧
  participant S as スキャン(SC-08)
  participant VM as ItemListViewModel
  participant R as ItemRepository
  U->>L: スキャン
  L->>S: 遷移
  U->>S: コードをかざす
  S->>L: 正規化した値を返す
  L->>VM: onScanned(code)
  VM->>R: findByBarcode(code)
  alt 1件
    VM->>L: 行を選択・スクロールし詳細を開く
  else 複数件
    VM->>L: 一致した行に絞り込み
  else 0件
    VM->>L: SC-09 未登録の確認 → 新しく登録ならバーコード入りで F2 へ
  end
```

### 6.9 F15・F16・F18: バックアップ・復元・自動バックアップ

```mermaid
sequenceDiagram
  actor U as ユーザー
  participant D as データの管理(SC-11)
  participant B as BackupManager
  participant R as Room
  participant W as AutoBackupWorker
  U->>D: バックアップを作る → 保存先を選ぶ
  D->>B: export(出力先)
  B->>R: 全件を読む（1トランザクション）
  B-->>D: N件・M枚
  U->>D: バックアップから復元 → ファイルを選ぶ
  D->>B: readManifest
  D->>U: 確認（今のデータはすべて置き換わる）
  U->>D: 復元する
  D->>B: restore
  B->>B: 一時フォルダに展開・検証
  B->>R: 全削除＋登録（1トランザクション）
  B->>B: 写真を入れ替え
  Note over W: 予定の日時（WorkManager）
  W->>B: export(保存先フォルダ/whovt-autobackup-….zip)
  W->>W: 古い自動バックアップを世代数まで削除
  W->>W: 結果を記録・次の予定を登録
```

---

## 7. 状態モデル（ViewModel）

```kotlin
// 一覧
data class ItemListUiState(
    val rows: List<ItemRowUi>,          // ソート済み
    val selectedItemId: Long?,
    val sortKey: SortKey,
    val ascending: Boolean,
    val visibleColumns: Set<Column>,
    val showDetailFor: Long?,           // 詳細ダイアログ表示対象
    val barcodeFilter: String?,         // スキャン検索で複数件のときの絞り込み
    val unregisteredBarcode: String?,   // SC-09 を表示中のバーコード
)

// 追加フロー（撮影画面・入力画面で共有）
data class ItemDraft(
    val officialName: String = "",
    val shortName: String = "",
    val maker: String = "",
    val inboundDate: LocalDate? = null,
    val outboundDate: LocalDate? = null,
    val quantity: Int = 0,
    val address: String = "",
    val note: String = "",
    val photoPath: String? = null,      // 編集時: 登録済みの写真
    val photoTempPath: String? = null,  // 撮影・撮り直しした未確定の写真
    val barcode: String = "",
    val barcodeFormat: String = "",
) {
    companion object {
        // 追加（F1・F2 共通）の初期値
        fun newDefault(today: LocalDate) = ItemDraft(inboundDate = today, quantity = 1)
    }
}

// 写真から文字を拾う（SC-10）
data class RecognizedLine(val text: String, val box: Rect)   // box は画像上の座標
data class TextPickerUiState(
    val photoPath: String,
    val lines: List<RecognizedLine> = emptyList(),
    val selected: List<Int> = emptyList(),   // 選んだ順の行番号
    val pickedText: String = "",            // 選んだ行をつないだ文字（編集可）
    val loading: Boolean = true,
)
enum class TextTarget { OFFICIAL_NAME, SHORT_NAME, MAKER }
enum class AddFlow { PHOTO_FIRST, FORM_FIRST }
```

一覧の `rows` は `combine(itemRepository.observeAll(), settingsRepository.settings)` で生成し、ソート・表示設定の変更や DB 更新に自動追従する。

---

## 8. 非機能要件

| 区分 | 方針 |
|------|------|
| 性能 | 1万件で一覧の初期表示 1 秒以内、スクロールが滑らかであること（LazyColumn + key 指定） |
| 容量 | 写真は縮小保存で 1 枚数百KB。1万件で数GB規模になる点に留意 |
| オフライン | 全機能がオフラインで動作（バーコードの読み取り・台帳も端末内） |
| 画面回転 | 回転しても選択状態・入力途中の内容・ダイアログ表示を維持 |
| 操作性 | 手袋着用も想定し、ボタンは 48dp 以上。主要ボタンは画面下部に配置 |
| 読み取り速度 | コードを枠に入れてから1秒以内に確定すること。写真の文字認識は2秒以内に枠を表示すること |
| アプリサイズ | バーコード・文字認識のモデルを同梱するためサイズが増える。ビルド後に実測して確認する |
| 文言 | 文字列は `strings.xml` に集約（将来の多言語対応に備える） |
| バックアップ | Android 自動バックアップ（Google ドライブ）の対象外とし（1アプリ 25MB までで写真が入らないため）、アプリのバックアップ・復元（F15・F16・F18）で対応する |
| 異常に強いこと | カメラ・読み取りの部品（ML Kit）を起動できない、撮影に失敗したなどのときは、アプリを落とさずに知らせる（8.2） |
| 原因の調べやすさ | 異常終了とそのほかの問題を端末に記録し、利用者が担当者に送れるようにする（8.1） |

### 8.1 エラーの記録

| 記録 | 中身 | 残し方 |
|------|------|--------|
| 異常終了 | 日時・スレッド・エラーの内容（スタックトレース）・アプリの版・機種・Android の版 | 最後の1件（`files/crash/last_crash.txt`）。落ちる直前に書き、OS の「停止しました」の処理に渡す |
| そのほかの問題 | 何をしていたか（例：「バーコード読み取りのカメラを起動できなかった」）と、上と同じ内容 | 最新20件・64KB まで（`files/crash/problems.txt`） |

- 品物のデータ・写真は記録に入れない。
- 次に起動したとき、前回異常終了していたら「前回、アプリが異常終了しました」と出し、「記録を送る」（Android の共有画面。メール・チャットなどを選ぶ）か「あとで」を選べる。1回の異常終了につき1回だけ出す。
- データの管理（SC-11）の最後に「エラーの記録」を置き、記録の件数・最後の異常終了の日時と、「記録を送る」「記録を消す」を出す。
- リリース版の記録は名前が縮められている（R8）。原因を読むには、その版をビルドしたときの `app/build/outputs/mapping/release/mapping.txt` で元に戻す（docs/release.md）。

### 8.2 カメラを起動できないとき

- バーコードの読み取り（SC-08）・撮影（SC-03）で、カメラまたは読み取りの部品を起動できなかったら、「カメラを起動できませんでした」と「もう一度試す」を出す。読み取りでは「番号を手入力」は使える。
- 撮影に失敗したら「撮影できませんでした」を出し、撮り直せる。
- 1フレームの読み取りで例外が出たら、そのフレームを捨てて続ける。
- いずれも「そのほかの問題」に記録する（8.1）。

---

## 9. テスト方針

| 種別 | 対象 | 手段 |
|------|------|------|
| 単体 | ISBN の判定（978・979、9790 除外、2段目、ハイフン・10桁の手入力）、書籍DBの応答の読み取り（巻数・サブタイトルの並べ方・著者名の整え方・年月だけの日付・表紙の URL）、書籍DBの順番（openBD → 国立国会図書館サーチ → Google Books）・やり直し、年月だけの日付、検索（部分一致・完全一致、文字の違いを区別しない、タグ、種類、期間の両端、日付のない品物、AND）、自動バックアップの次回日時の計算（毎日・毎週・毎月・月末）、世代管理で消すファイルの選び方、CSV の書き方（BOM・囲み・`"` の扱い）、ソート（Collator・null 末尾・二次ソート）、バリデーション、単一選択ロジック、写真差し替え・削除時のファイル処理、バーコードの正規化（UPC-A→13桁・チェックデジット）、台帳の自動入力（空欄だけ埋める）、スキャン検索の0件・1件・複数件の振り分け、文字を拾う（選んだ順につなぐ・置き換え／後ろに足す）、入力候補（部分一致・前方一致優先・全角半角とかなの違いを無視・最大5件） | JUnit |
| DB | バックアップ → 全削除 → 復元で元どおりになること、壊れたファイル・新しすぎる形式で今のデータが変わらないこと、写真の欠け（Robolectric）、入庫・出庫 UPDATE、数量0時の出庫拒否、編集 UPDATE、削除、TypeConverter、バーコード検索、登録・編集時の台帳更新、削除後も台帳が残ること | Room in-memory DB（Instrumented） |
| UI | 一覧の選択→詳細→入庫/出庫→閉じる、表示設定の反映、追加2フロー（初期値の確認含む）、編集（写真撮り直し含む）、削除→選択解除 | Compose UI Test |
| UI（追加） | ISBN の入力で書籍情報が入り見出しが変わる・表紙の画像が写真になる・台帳から入る・見つからない、表示設定の併記、スキャン検索（1件→詳細、複数件→絞り込み、0件→新規登録）、バーコード欄の読み取りと自動入力、文字を拾う画面で枠を選んで欄に入れる | Compose UI Test（読み取り部分は差し替え） |
| 手動 | 実機での撮影、暗所撮影、権限拒否時の挙動、回転、実物の JAN・QR の読み取り（小さいラベル・曲面・反射・暗所）、実際の商品パッケージでの文字認識（縦書き・ロゴ・小さい文字・曲面） | 実機確認 |

---

## 10. 実装ステップ（案）

1. プロジェクト雛形作成（Compose / Hilt / Room / Navigation / DataStore 導入）
2. データ層（Entity・DAO・Repository・PhotoStorage・設定Repository）と単体テスト
3. 一覧画面（表示・単一選択・ソート・表示設定）
4. 詳細ダイアログ（表示・入庫・出庫）
5. 入力フォーム（追加・編集共通）
6. 撮影画面（CameraX）と追加2フローの結合
7. 編集（写真撮り直し含む）・削除
8. バーコード（スキャン画面・正規化・台帳・入力フォームへの組み込み・撮影写真からの読み取り）
9. スキャン検索（一覧の絞り込み・未登録の確認）
10. 写真から文字を拾う（文字認識・SC-10・入力フォームへの組み込み）
11. バックアップ・復元・CSV・自動バックアップ（SC-11）
12. UI テスト・実機確認・仕上げ

---

## 11. 要確認事項

要件から判断できない点。現時点では（　）内の想定で設計している。

| No | 内容 | 現在の想定 |
|----|------|-----------|
| Q1 | 入力先行（F2）でも入庫日=当日・数量=1 を初期値にするか | **決定**: F1 と同じ初期値を入れる（変更可） |
| Q2 | 必須項目はどれか | 商品名正式名称のみ必須 |
| Q3 | 品物の編集・削除機能は必要か | **決定**: 詳細ダイアログに「編集」「削除」を追加（F10・F11） |
| Q4 | F2 で撮影をキャンセルしたとき、写真なしで保存してよいか | **決定**: F2 に「写真なしで保存」ボタンを追加し、写真なしでも登録できる。写真はあとから編集で足せる |
| Q5 | 写真の複数枚登録は必要か | 1品物1枚。登録後の差し替えは編集の「写真を撮り直す」で対応 |
| Q14 | 編集で写真だけを削除（写真なしに）できる必要があるか | 不要（撮り直しのみ）とする |
| Q15 | バーコードから正式名称・メーカー名を入力するか | **決定**: 段階1（アプリ内のバーコード台帳による自動入力）とスキャン検索を入れる（F12・F13）。経緯は [バーコード検討資料](barcode-study.md) |
| Q16 | 1つの品物に複数のバーコード（例: 商品の JAN と箱の QR）を登録したいか | 1品物1バーコード。必要ならバーコードを別テーブルにして複数持てるようにする |
| Q17 | JAN のネット検索（段階3）を入れるか | 未定。JAN付きの市販品が多く、倉庫内でネットにつながるため効果は見込める。台帳にない JAN のとき、Yahoo! 商品検索 API の結果を候補として出す想定 |
| Q18 | QR の中身の形式（品番だけか、URLや複数項目か） | 中身をそのまま1つの値として扱う。形式が決まっているなら、品番だけを取り出すなどの処理を追加 |
| Q19 | 商品写真から正式名称・メーカー名を読み取るか | **決定**: 方式A（端末内の文字認識で読み、タップして欄に入れる）を入れる（F14）。生成AIによる自動入力（方式C）は、写真の社外送信・費用・中継サーバーの確認後に判断。[写真読み取り検討資料](image-recognition-study.md) |
| Q20 | 縦書きのパッケージが多いか | 横書きを前提に行ごとの枠を出す。縦書きが多いなら実機で読み取り具合を確認し、必要なら対応を検討 |
| Q6 | 数量が 0 の品物の扱い | 一覧に残す。出庫ボタンは無効化 |
| Q7 | 入庫・出庫の数量は常に 1 ずつか | 要件どおり 1 ずつ。まとめて入出庫したい場合は数量指定ダイアログを追加検討 |
| Q8 | 入出庫の履歴（いつ・何個）を残す必要があるか | 残さない（最終入庫日・最終出庫日のみ）。必要なら履歴テーブルを追加 |
| Q9 | 漢字の商品名を読み順（あいうえお順）でソートしたいか | 文字コード順に近い並びになる。読み順が必要なら「読み仮名」項目の追加が必要 |
| Q10 | アドレスの書式（例: 棚-段-列）を決めるか | 自由入力。書式が決まっているなら入力補助・バリデーションを追加 |
| Q11 | 検索・絞り込み機能は必要か | バーコードのスキャン検索は入れる（F13）。商品名・アドレスでの文字検索は対象外 |
| Q12 | 複数端末でのデータ共有・バックアップは必要か | **決定**: ZIP ファイルへのバックアップ・復元（F15・F16）、CSV 書き出し（F17）、自動バックアップ（F18）を入れる。保存先は社外のクラウドも可。複数端末での共有はしない。[バックアップ検討資料](backup-study.md) |
| Q21 | 復元で2台のデータを合算する必要があるか | 合算しない（今のデータをすべて置き換える） |
| Q25 | 検索の条件を OR（どれかを満たす）でも組み合わせたいか | AND だけ。必要なら条件ごとに AND／OR を選べるようにする |
| Q23 | 1つの品物に複数のタグを付けたいか | 1つだけ（分類として使い、ソートにも使うため）。複数にするなら、品物とタグの対応表を足し、ソートの決め方を変える |
| Q24 | 最初から用意したタグ（小説・コミック・CD・DVD・プラモデル・雑誌）を削除できるようにするか | 削除できない。追加したタグだけ削除できる |
| Q26 | 国立国会図書館サーチ API の利用申請 | 一般企業の利用は営利目的にあたり、利用申請が必要。会社として申請する（openBD で見つからないときだけ使う） |
| Q27 | Google Books API を使うか | 使わない（初版）。国立国会図書館サーチで見つからない本が多ければ、API キーを取って `local.properties` に書く |
| Q28 | 書籍名に巻数・サブタイトルを付けるか | 付ける（「書籍名 巻数 サブタイトル」の順。区切りは半角スペース） |
| Q30 | 表紙の画像がほとんど取れない | いまの openBD には表紙がない。表紙が必要なら Google Books の API キーを設定する（それでも openBD・国立国会図書館サーチで見つかった本は Google Books を引かないので、表紙は入らない）。必要なら「表紙だけは Google Books からも探す」ように変える |
| Q31 | 最初の書籍DBで項目が欠けているとき（例：出版年月日がない）、次の書籍DBで補うか | 補わない（最初に見つかった書籍DBの値だけを使う）。必要なら補うように変える |
| Q29 | ISBN だが書籍DBに見つからないとき、種類を書籍にするか | する（ISBN は書籍の番号のため） |
| Q22 | バックアップファイルにパスワードを付けるか | 付けない（初版）。社外のクラウドに置くので、必要になれば追加する |
| Q13 | 入庫・出庫時に確認ダイアログは必要か | 確認なしで即時反映（誤操作時の取り消し手段を検討） |
