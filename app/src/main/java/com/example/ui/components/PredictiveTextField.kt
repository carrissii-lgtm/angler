package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

fun findBestPrefixCompletion(query: String, candidates: List<String>): String? {
  if (query.isBlank()) return null
  return candidates.firstOrNull { candidate ->
    candidate.length > query.length && candidate.startsWith(query, ignoreCase = true)
  }
}

fun findPredictiveMatches(
  query: String,
  candidates: List<String>,
  maxItems: Int = 5,
): List<String> {
  val distinct = candidates.asSequence().map { it.trim() }.filter { it.isNotBlank() }.distinctBy {
    it.lowercase()
  }
  val trimmed = query.trim()
  if (trimmed.isEmpty()) {
    return distinct.take(maxItems).toList()
  }
  val prefixMatches =
    distinct.filter {
      it.startsWith(trimmed, ignoreCase = true) && !it.equals(trimmed, ignoreCase = true)
    }
  val containsMatches =
    distinct.filter {
      !it.startsWith(trimmed, ignoreCase = true) && it.contains(trimmed, ignoreCase = true)
    }
  return (prefixMatches + containsMatches).take(maxItems).toList()
}

private class InlineGhostVisualTransformation(
  private val completionSuffix: String,
  private val ghostColor: Color,
) : VisualTransformation {
  override fun filter(text: AnnotatedString): TransformedText {
    if (completionSuffix.isEmpty()) {
      return TransformedText(text, OffsetMapping.Identity)
    }
    val originalLen = text.length
    val combined = buildAnnotatedString {
      append(text)
      withStyle(SpanStyle(color = ghostColor)) {
        append(completionSuffix)
      }
    }
    val offsetMapping =
      object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int = offset.coerceIn(0, originalLen)

        override fun transformedToOriginal(offset: Int): Int = offset.coerceIn(0, originalLen)
      }
    return TransformedText(combined, offsetMapping)
  }
}

@Composable
fun PredictiveTextField(
  value: String,
  onValueChange: (String) -> Unit,
  suggestions: List<String>,
  label: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  textFieldModifier: Modifier = Modifier,
  placeholder: @Composable (() -> Unit)? = null,
  leadingIcon: @Composable (() -> Unit)? = null,
  extraTrailingIcon: @Composable (() -> Unit)? = null,
  singleLine: Boolean = true,
  maxLines: Int = if (singleLine) 1 else 3,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
  showSuggestionsWhenEmptyAndFocused: Boolean = false,
  onSuggestionSelected: ((String) -> Unit)? = null,
) {
  var isFocused by remember { mutableStateOf(false) }

  val dedupedSuggestions =
    remember(suggestions) {
      suggestions.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    }

  val prefixCompletion =
    remember(value, dedupedSuggestions, singleLine) {
      if (!singleLine || value.isBlank()) null
      else findBestPrefixCompletion(value, dedupedSuggestions)
    }

  val matchingChips =
    remember(value, dedupedSuggestions, isFocused, showSuggestionsWhenEmptyAndFocused) {
      if (!isFocused) emptyList()
      else if (value.isBlank() && !showSuggestionsWhenEmptyAndFocused) emptyList()
      else findPredictiveMatches(value, dedupedSuggestions, maxItems = 5)
    }

  val ghostColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
  val completionSuffix =
    if (isFocused && prefixCompletion != null && prefixCompletion.length > value.length) {
      prefixCompletion.substring(value.length)
    } else {
      ""
    }

  val visualTransformation =
    remember(completionSuffix, ghostColor) {
      if (completionSuffix.isEmpty()) VisualTransformation.None
      else InlineGhostVisualTransformation(completionSuffix, ghostColor)
    }

  Column(modifier = modifier) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = label,
      placeholder = placeholder,
      leadingIcon = leadingIcon,
      trailingIcon = {
        if (prefixCompletion != null || extraTrailingIcon != null) {
          Row {
            if (prefixCompletion != null) {
              IconButton(
                onClick = {
                  onValueChange(prefixCompletion)
                  onSuggestionSelected?.invoke(prefixCompletion)
                }
              ) {
                Icon(
                  imageVector = Icons.Rounded.AutoFixHigh,
                  contentDescription = "Auto-complete with $prefixCompletion",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
            extraTrailingIcon?.invoke()
          }
        }
      },
      singleLine = singleLine,
      maxLines = maxLines,
      keyboardOptions = keyboardOptions,
      keyboardActions = keyboardActions,
      visualTransformation = visualTransformation,
      modifier =
        textFieldModifier
          .fillMaxWidth()
          .onFocusChanged { focusState -> isFocused = focusState.isFocused },
    )

    AnimatedVisibility(visible = matchingChips.isNotEmpty()) {
      Column {
        Spacer(Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          matchingChips.forEach { candidate ->
            SuggestionChip(
              onClick = {
                onValueChange(candidate)
                onSuggestionSelected?.invoke(candidate)
              },
              shape = RoundedCornerShape(10.dp),
              label = {
                Text(
                  text = candidate,
                  style = MaterialTheme.typography.labelMedium,
                  maxLines = 1,
                )
              },
              icon =
                if (candidate.equals(prefixCompletion, ignoreCase = true)) {
                  {
                    Icon(
                      imageVector = Icons.Rounded.AutoFixHigh,
                      contentDescription = null,
                      modifier = Modifier.size(14.dp),
                    )
                  }
                } else {
                  null
                },
            )
          }
        }
      }
    }
  }
}
