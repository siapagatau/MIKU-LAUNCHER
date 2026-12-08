package com.termux.miku

import androidx.compose.ui.graphics.Color

// Palet UI: gaya "kaca" (glass) di atas latar foto. Tidak ada pengaturan tema warna: aksen selalu putih.
val GlassTint = Color(0x33FFFFFF)        // isi kaca
val GlassBorder = Color(0xB3FFFFFF)      // garis tepi kaca
val InkDark = Color(0xFF1B1D22)          // kartu gelap (kalender)
val Good = Color(0xFF3DDC84)
val Bad = Color(0xFFFF6B6B)

// Dipakai jendela FLOATING (view native) dan latar sheet.
val FloatAccent = Color(0xFFFFFFFF)
val FloatBgDark = Color(0xFF111113)
val CtrlPanelColor = Color(0xFF1C1C1E)
val PadLineColor = Color(0xFF232325)
val BackdropColor = FloatBgDark

// Teks di atas kaca terang (latar foto cerah): biru-tua gelap supaya terbaca.
val Ink = Color(0xFF14263F)
val InkDim = Color(0xB314263F)
val SkyFallback = Color(0xFF3B8FE8)

// Kartu pengaturan (sheet Setelan)
val CardFill = Color(0x40FFFFFF)
val CardStroke = Color(0x80FFFFFF)
val HairlineInk = Color(0x1A14263F)
val ChipOff = Color(0x3314263F)
