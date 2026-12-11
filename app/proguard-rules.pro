# ML Kit and Room ship their own consumer rules. Add app-specific rules here.

# ML Kit（バーコード・文字認識）は、部品の登録クラス（ComponentRegistrar）をリフレクションで作る。
# AGP 9 の R8（厳密な完全モード）はクラスを残しても引数なしコンストラクタを消すため、
# 登録できずに BarcodeScanning.getClient() が null で落ちていた（2026-12-11、実機のリリース版）。
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
