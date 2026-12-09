package org.fossify.keyboard.dialogs

import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.extensions.beGoneIf
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.views.MyAppCompatCheckbox
import org.fossify.commons.views.MyTextView
import org.fossify.keyboard.R
import org.fossify.keyboard.databinding.DialogSmartInputBinding
import org.fossify.keyboard.extensions.config
import org.fossify.keyboard.extensions.getKeyboardLanguageText
import org.fossify.keyboard.inputmethods.SmartInputFeature

/**
 * Lets the user pick the enabled keyboards [feature] is on for. Enabled keyboards that do not
 * support it are listed below, under their own title.
 */
class SmartInputDialog(
    private val activity: BaseSimpleActivity,
    private val feature: SmartInputFeature,
    private val callback: () -> Unit
) {
    init {
        val config = activity.config
        val binding = DialogSmartInputBinding.inflate(activity.layoutInflater)
        val (available, unavailable) = config.selectedLanguages
            .sortedBy { activity.getKeyboardLanguageText(it) }
            .partition { feature.supports(it) }

        val availableList = binding.smartInputAvailableList
        val checkboxes = available.associateWith { language ->
            val item = activity.layoutInflater.inflate(R.layout.language_checkbox_item, availableList, false)
            availableList.addView(item)
            item.findViewById<MyAppCompatCheckbox>(R.id.language_checkbox).apply {
                text = activity.getKeyboardLanguageText(language)
                isChecked = config.isSmartInputOn(feature, language)
            }
        }
        unavailable.forEach { language ->
            val item = activity.layoutInflater.inflate(
                R.layout.item_unavailable_keyboard, binding.smartInputUnavailableList, false
            ) as MyTextView
            item.text = activity.getKeyboardLanguageText(language)
            binding.smartInputUnavailableList.addView(item)
        }

        binding.apply {
            val primaryColor = activity.getProperPrimaryColor()
            smartInputAvailableLabel.setTextColor(primaryColor)
            smartInputUnavailableLabel.setTextColor(primaryColor)
            smartInputNoneAvailable.beGoneIf(available.isNotEmpty())
            smartInputDivider.beGoneIf(unavailable.isEmpty())
            smartInputUnavailableLabel.beGoneIf(unavailable.isEmpty())
        }

        activity.getAlertDialogBuilder()
            .setNegativeButton(R.string.cancel) { dialog, _ -> dialog.dismiss() }
            .setPositiveButton(R.string.ok) { _, _ ->
                checkboxes.forEach { (language, checkbox) ->
                    config.setSmartInputOn(feature, language, checkbox.isChecked)
                }
                callback()
            }
            .apply {
                activity.setupDialogStuff(binding.root, this, feature.title)
            }
    }
}
