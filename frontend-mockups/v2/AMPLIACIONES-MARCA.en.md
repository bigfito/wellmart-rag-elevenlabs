[Español (México)](AMPLIACIONES-MARCA.md) · **English (US)**

# Proposed brand extensions for v2

**Status** The [brand guide](../../branding/BRANDING.en.md) and its [Spanish edition](../../branding/BRANDING.md) include these extensions as of version 1.3. The team approved the visual direction for v2 on December 19, 2026. All 23 operational views are now in `src/main/resources/`.

The logo, color palette, three typefaces, tone of voice, business states, and accessibility rules stay the same. The extensions introduce no new colors.

| No. | Proposal | Existing guidelines | Rationale |
|---:|---|---|---|
| 1 | Use an 80 px desktop navigation rail in `primario-900` green, with icons and labels | Section 12.2 specifies a 64 px white bar and 72 or 240 px navigation | The rail frees up vertical space for the conversation and takes up 5.6% of a 1440 px screen. At 72 px, the “Conversación” label touched both edges |
| 2 | Use the compact `W` mark inside the desktop app. Keep the full logo on the sign-in screen and below 1024 px | Sections 4 and 12.2 place the full logo in the top bar | The full logo requires a white background |
| 3 | Use a 40–64 px headline on the sign-in and welcome screens only | Section 7 sets h1 at 32 px | A larger headline gives the entry screens visual emphasis while preserving space on work screens |
| 4 | Set the operator’s question in Fraunces at 26 px in `primario-800`, or 22 px on mobile | Section 13.1 specifies a right-aligned green bubble | Each turn reads as a question and answer, making the conversation easier to review |
| 5 | Set the conclusion of each answer at 20 px with a 30 px line height | Section 7 specifies 16 px body text with a 24 px line height | Readers can distinguish the direct answer from details and conditions |
| 6 | Add an **Evidence Thread** with a highlighted phrase, a connecting line, and a passage with the citation marked, all in the primary color scale | Section 13.2 opens citation details in a panel | Readers can see which phrase supports each passage. The existing dialog still shows the full record |
| 7 | Allow up to 432 px for the Evidence, History, and Memory side panel | Section 8 specifies a 360 px panel | Longer lines make the full passage easier to read |
| 8 | Use a 56 px search field with a 16 px corner radius in FAQs, Policies, and Sources | Section 12.4 specifies 44 px fields with an 8 px radius | Search stands out as the main action in each catalog |

The voice concept also uses Tabler’s `microphone` icon. The current icon set omits it. It remains a proposal for the voice phase, outside version 1.3 of the brand guide.

The new dimensions appear at the top of [base.css](css/base.css) and in the production stylesheet at `src/main/resources/static/css/base.css`.
