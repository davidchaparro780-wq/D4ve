package com.auraplayer.widget

import com.auraplayer.R

/** Widget compacto 2x2 con carátula grande, título, artista y controles. */
class DaVEAppWidgetSquareProvider : DaVEAppWidgetProvider() {
    override val layoutRes: Int get() = R.layout.widget_dave_square
}
