package com.example.liftfuel.domain.recommendation

data class TipText(val title: String, val message: String, val reason: String)

/**
 * Turns a [TipDraft] into words. The app uses string resources (English or Ukrainian,
 * whatever the phone uses when the tip is created); tests can plug in anything.
 */
interface TipTexts {
    fun calorie(tip: TipDraft.Calorie): TipText
    fun increaseWeight(tip: TipDraft.IncreaseWeight): TipText
    fun protein(tip: TipDraft.Protein): TipText

    fun textFor(tip: TipDraft): TipText = when (tip) {
        is TipDraft.Calorie -> calorie(tip)
        is TipDraft.IncreaseWeight -> increaseWeight(tip)
        is TipDraft.Protein -> protein(tip)
    }
}
