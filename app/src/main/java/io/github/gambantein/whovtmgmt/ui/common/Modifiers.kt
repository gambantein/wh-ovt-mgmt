package io.github.gambantein.whovtmgmt.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** 説明付きのタップ可能領域（読み上げ用にボタンとして扱う） */
fun Modifier.androidClickable(description: String, onClick: () -> Unit): Modifier =
    this.semantics { contentDescription = description }
        .clickable(role = Role.Button, onClick = onClick)
