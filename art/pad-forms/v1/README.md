# Pad forms, set v1

Christmas pad forms for the 3×3 grid, drawn for Zenezing (own work, no third-party art).
File name: `pad_<form>_<variant>.svg`; `pad_` keeps them apart from the stage art of the same name (reindeer, star, snowflake), and the name is a valid Android resource name.

- The 12 forms of the set: bell, bow, candle, gingerbread, heart, house, pinecone, reindeer, snowflake, snowman, star, tree.
- Spare: `pad_bauble_classic.svg`, the bauble of the earlier code-drawn forms.

The app holds the 12 forms' paths as text (`shared/src/commonMain/kotlin/com/pdcraft/zenezing/domain/festive/PadFormArt.kt`), which `PadFormArtParityTests` compares with these files: a changed file fails that test until its path in the code is updated. The spare is not used.
