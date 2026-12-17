package com.example.core.network

import com.example.core.PlayItem

/** What the player gets for one channel of a list. The id is unique inside the list (the same address can appear twice). */
fun Channel.toPlayItem() = PlayItem("c$index", name, url, isLive = ChannelUrls.isLive(url), logo = logo.ifEmpty { null })
