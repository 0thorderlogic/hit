package com.local.habitgrid.art

/** Tailwind CSS colour families. The key is what's stored in the JSON. */
class Hue(
    val key: String, val label: String,
    val c200: Int, val c500: Int, val c600: Int, val c700: Int, val c800: Int, val c900: Int,
    val gray: Boolean,
)

val Hues: List<Hue> = listOf(
    Hue("red", "Red", 0xFFFECACA.toInt(), 0xFFEF4444.toInt(), 0xFFDC2626.toInt(), 0xFFB91C1C.toInt(), 0xFF991B1B.toInt(), 0xFF7F1D1D.toInt(), false),
    Hue("orange", "Orange", 0xFFFED7AA.toInt(), 0xFFF97316.toInt(), 0xFFEA580C.toInt(), 0xFFC2410C.toInt(), 0xFF9A3412.toInt(), 0xFF7C2D12.toInt(), false),
    Hue("amber", "Amber", 0xFFFDE68A.toInt(), 0xFFF59E0B.toInt(), 0xFFD97706.toInt(), 0xFFB45309.toInt(), 0xFF92400E.toInt(), 0xFF78350F.toInt(), false),
    Hue("yellow", "Yellow", 0xFFFEF08A.toInt(), 0xFFEAB308.toInt(), 0xFFCA8A04.toInt(), 0xFFA16207.toInt(), 0xFF854D0E.toInt(), 0xFF713F12.toInt(), false),
    Hue("lime", "Lime", 0xFFD9F99D.toInt(), 0xFF84CC16.toInt(), 0xFF65A30D.toInt(), 0xFF4D7C0F.toInt(), 0xFF3F6212.toInt(), 0xFF365314.toInt(), false),
    Hue("green", "Green", 0xFFBBF7D0.toInt(), 0xFF22C55E.toInt(), 0xFF16A34A.toInt(), 0xFF15803D.toInt(), 0xFF166534.toInt(), 0xFF14532D.toInt(), false),
    Hue("emerald", "Emerald", 0xFFA7F3D0.toInt(), 0xFF10B981.toInt(), 0xFF059669.toInt(), 0xFF047857.toInt(), 0xFF065F46.toInt(), 0xFF064E3B.toInt(), false),
    Hue("teal", "Teal", 0xFF99F6E4.toInt(), 0xFF14B8A6.toInt(), 0xFF0D9488.toInt(), 0xFF0F766E.toInt(), 0xFF115E59.toInt(), 0xFF134E4A.toInt(), false),
    Hue("cyan", "Cyan", 0xFFA5F3FC.toInt(), 0xFF06B6D4.toInt(), 0xFF0891B2.toInt(), 0xFF0E7490.toInt(), 0xFF155E75.toInt(), 0xFF164E63.toInt(), false),
    Hue("sky", "Sky", 0xFFBAE6FD.toInt(), 0xFF0EA5E9.toInt(), 0xFF0284C7.toInt(), 0xFF0369A1.toInt(), 0xFF075985.toInt(), 0xFF0C4A6E.toInt(), false),
    Hue("blue", "Blue", 0xFFBFDBFE.toInt(), 0xFF3B82F6.toInt(), 0xFF2563EB.toInt(), 0xFF1D4ED8.toInt(), 0xFF1E40AF.toInt(), 0xFF1E3A8A.toInt(), false),
    Hue("indigo", "Indigo", 0xFFC7D2FE.toInt(), 0xFF6366F1.toInt(), 0xFF4F46E5.toInt(), 0xFF4338CA.toInt(), 0xFF3730A3.toInt(), 0xFF312E81.toInt(), false),
    Hue("violet", "Violet", 0xFFDDD6FE.toInt(), 0xFF8B5CF6.toInt(), 0xFF7C3AED.toInt(), 0xFF6D28D9.toInt(), 0xFF5B21B6.toInt(), 0xFF4C1D95.toInt(), false),
    Hue("purple", "Purple", 0xFFE9D5FF.toInt(), 0xFFA855F7.toInt(), 0xFF9333EA.toInt(), 0xFF7E22CE.toInt(), 0xFF6B21A8.toInt(), 0xFF581C87.toInt(), false),
    Hue("fuchsia", "Fuchsia", 0xFFF5D0FE.toInt(), 0xFFD946EF.toInt(), 0xFFC026D3.toInt(), 0xFFA21CAF.toInt(), 0xFF86198F.toInt(), 0xFF701A75.toInt(), false),
    Hue("pink", "Pink", 0xFFFBCFE8.toInt(), 0xFFEC4899.toInt(), 0xFFDB2777.toInt(), 0xFFBE185D.toInt(), 0xFF9D174D.toInt(), 0xFF831843.toInt(), false),
    Hue("rose", "Rose", 0xFFFECDD3.toInt(), 0xFFF43F5E.toInt(), 0xFFE11D48.toInt(), 0xFFBE123C.toInt(), 0xFF9F1239.toInt(), 0xFF881337.toInt(), false),
    Hue("slate", "Slate", 0xFFE2E8F0.toInt(), 0xFF64748B.toInt(), 0xFF475569.toInt(), 0xFF334155.toInt(), 0xFF1E293B.toInt(), 0xFF0F172A.toInt(), true),
    Hue("gray", "Gray", 0xFFE5E7EB.toInt(), 0xFF6B7280.toInt(), 0xFF4B5563.toInt(), 0xFF374151.toInt(), 0xFF1F2937.toInt(), 0xFF111827.toInt(), true),
    Hue("zinc", "Zinc", 0xFFE4E4E7.toInt(), 0xFF71717A.toInt(), 0xFF52525B.toInt(), 0xFF3F3F46.toInt(), 0xFF27272A.toInt(), 0xFF18181B.toInt(), true),
    Hue("neutral", "Neutral", 0xFFE5E5E5.toInt(), 0xFF737373.toInt(), 0xFF525252.toInt(), 0xFF404040.toInt(), 0xFF262626.toInt(), 0xFF171717.toInt(), true),
    Hue("stone", "Stone", 0xFFE7E5E4.toInt(), 0xFF78716C.toInt(), 0xFF57534E.toInt(), 0xFF44403C.toInt(), 0xFF292524.toInt(), 0xFF1C1917.toInt(), true),
)
