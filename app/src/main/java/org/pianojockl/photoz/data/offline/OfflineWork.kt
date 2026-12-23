package org.pianojockl.photoz.data.offline

const val ARG_SHARE_ID = "shareId"
const val ARG_PATH = "path"
const val ARG_MODE = "mode"
const val ARG_RECURSIVE = "recursive"

fun offlineWorkName(shareId: String, path: String): String = "offline:$shareId:$path"
