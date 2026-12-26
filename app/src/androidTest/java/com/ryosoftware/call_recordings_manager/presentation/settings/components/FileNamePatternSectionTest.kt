package com.ryosoftware.call_recordings_manager.presentation.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError
import com.ryosoftware.call_recordings_manager.presentation.settings.PatternUiState
import com.ryosoftware.call_recordings_manager.testing.SPANISH
import com.ryosoftware.call_recordings_manager.testing.WithLocale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FileNamePatternSectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(error: PatternError? = null, example: String? = null) {
        composeRule.setContent {
            WithLocale(SPANISH) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    FileNamePatternSection(
                        state = PatternUiState(
                            draft = FileNamePatternConfig.DEFAULT,
                            validationError = error,
                            exampleFileName = example,
                            hasUnsavedChanges = false,
                            isDefault = true,
                        ),
                        input = FileNamePatternConfig.DEFAULT,
                        onRestoreDefaultFormat = {},
                        onRegexChange = {},
                        onDateFormatChange = {},
                        onTimeFormatChange = {},
                        onSave = {},
                    )
                }
            }
        }
    }

    @Test
    fun fieldsAreShownWithAnExample() {
        show(example = "CallRecord_20261216-181652_684523524.m4a")

        composeRule.onNodeWithText("Patrón (expresión regular)").assertExists()
        composeRule.onNodeWithText("en la posición de la fecha", substring = true).assertExists()
        composeRule.onNodeWithText("en la posición de la hora", substring = true).assertExists()
        composeRule.onNodeWithText(
            "Ejemplo de nombre de archivo válido: CallRecord_20261216-181652_684523524.m4a",
        ).assertExists()
    }

    @Test
    fun errorsReplaceTheExample() {
        show(error = PatternError.EmptyRegex)

        composeRule.onNodeWithText("El patrón no puede estar vacío.").assertExists()
        composeRule.onNodeWithText("El patrón tiene errores. Corrígelos para ver un ejemplo.").assertExists()
    }

    @Test
    fun missingExampleIsExplained() {
        show()

        composeRule.onNodeWithText("No se ha podido generar un ejemplo.", substring = true).assertExists()
    }
}
