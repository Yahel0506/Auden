package dev.auden.sync

import kotlinx.serialization.json.JsonElement

/**
 * The library, kept the same on two linked devices (CONNECT_LINK.md, section 6). It is seen as records, each with a
 * version: when it last changed and which device changed it. The later version of a record wins on every side.
 */
enum class SyncCollection(val wire: String) { LIST("list"), DETAIL("detail"), ITEM("item"), ARTIST("artist"), PLAY("play") }

/** One record. [value] null: removed. */
data class SyncRecord(val id: String, val t: Long, val d: String, val value: JsonElement?)

/** A record's version alone, as an index carries it. */
data class SyncVersion(val id: String, val t: Long, val d: String)

typealias SyncRecords = Map<SyncCollection, List<SyncRecord>>

/**
 * [changed]: what is this phone's to tell every computer. [accepted]: what was taken from the incoming records, as
 * received, for the OTHER computers.
 */
data class SyncExchange(val changed: SyncRecords, val accepted: SyncRecords)
