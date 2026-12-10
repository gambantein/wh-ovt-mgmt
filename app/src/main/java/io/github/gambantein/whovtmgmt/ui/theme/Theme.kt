package io.github.gambantein.whovtmgmt.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 画面デザイン「デザイン共通ルール」の色 */
object AppColors {
    val Main = Color(0xFF1F5F73)        // アプリバー・主ボタン・入庫・自動入力した欄の枠
    val Accent = Color(0xFFF2A900)      // 追加ボタン・出庫・読み取り枠・選んだ文字
    val Danger = Color(0xFFC62828)      // 削除・エラー・必須マーク
    val SelectedRow = Color(0xFFEAF1F4) // 選んだ行・自動入力した欄の背景
    val Text = Color(0xFF1B262C)
    val Sub = Color(0xFF5E7C88)         // ラベル・日付・未選択の印
    val Line = Color(0xFFA9BCC4)
    val DarkSurface = Color(0xFF17323D)
    val SurfaceContainer = Color(0xFFF4F7F8)
}

private val LightColors = lightColorScheme(
    primary = AppColors.Main,
    onPrimary = Color.White,
    primaryContainer = AppColors.SelectedRow,
    onPrimaryContainer = AppColors.Main,
    secondary = AppColors.Accent,
    onSecondary = AppColors.Text,
    secondaryContainer = AppColors.Accent,
    onSecondaryContainer = AppColors.Text,
    tertiary = AppColors.Sub,
    error = AppColors.Danger,
    onError = Color.White,
    background = Color.White,
    onBackground = AppColors.Text,
    surface = Color.White,
    onSurface = AppColors.Text,
    surfaceVariant = AppColors.SelectedRow,
    onSurfaceVariant = AppColors.Sub,
    outline = AppColors.Line,
    inverseSurface = AppColors.DarkSurface,
    // メニュー・ダイアログ・ボトムシートの背景（Material 3 既定の薄紫を使わない）
    surfaceBright = Color.White,
    surfaceDim = AppColors.SelectedRow,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = AppColors.SurfaceContainer,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = AppColors.SelectedRow,
)

/** 設計書 共通ルール: 画面タイトル 20sp 太字／一覧の商品名 16sp／補足 14sp */
private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
)

@Composable
fun WarehouseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, typography = AppTypography, content = content)
}
