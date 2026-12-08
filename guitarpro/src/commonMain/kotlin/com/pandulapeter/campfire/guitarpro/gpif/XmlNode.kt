/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.gpif

import com.pandulapeter.campfire.guitarpro.reader.GuitarProException

/**
 * One element of a `score.gpif`, with the little of XML such a file uses: elements, attributes, text, CDATA and the predefined
 * entities. A DTD is refused, and so is a document with more elements, or nested deeper, than any score has.
 */
internal class XmlNode(val name: String, val attributes: Map<String, String>) {

    val children = mutableListOf<XmlNode>()
    private val content = StringBuilder()

    val text: String get() = content.toString().trim()

    fun child(name: String): XmlNode? = children.firstOrNull { it.name == name }

    fun childText(name: String): String = child(name)?.text.orEmpty()

    fun all(name: String): List<XmlNode> = children.filter { it.name == name }

    /** The words of the child called [name], which a file writes with spaces between them. */
    fun words(name: String): List<String> = childText(name).split(' ', '\n', '\t', '\r').filter { it.isNotEmpty() }

    companion object {

        fun parse(xml: String): XmlNode = Parser(xml).document()

        private class Parser(private val xml: String) {
            private var position = 0
            private var count = 0

            fun document(): XmlNode {
                val stack = mutableListOf(XmlNode("", emptyMap()))
                while (position < xml.length) {
                    when {
                        xml[position] != '<' -> {
                            val end = xml.indexOf('<', position).takeIf { it >= 0 } ?: xml.length
                            stack.last().content.append(decoded(position, end))
                            position = end
                        }
                        xml.startsWith("<![CDATA[", position) -> {
                            val end = found("]]>", position + 9)
                            stack.last().content.append(xml, position + 9, end)
                            position = end + 3
                        }
                        xml.startsWith("<!--", position) -> position = found("-->", position + 4) + 3
                        xml.startsWith("<?", position) -> position = found("?>", position + 2) + 2
                        xml.startsWith("<!", position) -> corrupt()
                        xml.startsWith("</", position) -> {
                            val end = found(">", position + 2)
                            if (stack.size == 1 || xml.substring(position + 2, end).trim() != stack.last().name) corrupt()
                            stack.removeAt(stack.lastIndex)
                            position = end + 1
                        }
                        else -> element(stack)
                    }
                }
                if (stack.size != 1) corrupt()
                return stack.first().children.firstOrNull() ?: corrupt()
            }

            private fun element(stack: MutableList<XmlNode>) {
                if (++count > MAX_ELEMENTS) corrupt()
                position++
                val name = word()
                val attributes = mutableMapOf<String, String>()
                while (true) {
                    spaces()
                    val next = xml.getOrNull(position) ?: corrupt()
                    if (next == '>' || next == '/') break
                    val key = word()
                    spaces()
                    if (xml.getOrNull(position++) != '=') corrupt()
                    spaces()
                    val quote = xml.getOrNull(position++)
                    if (quote != '"' && quote != '\'') corrupt()
                    val end = found(quote.toString(), position)
                    attributes[key] = decoded(position, end)
                    position = end + 1
                }
                val node = XmlNode(name, attributes)
                stack.last().children += node
                if (xml[position] == '/') {
                    position++
                } else {
                    stack += node
                    if (stack.size > MAX_DEPTH) corrupt()
                }
                if (xml.getOrNull(position++) != '>') corrupt()
            }

            private fun word(): String {
                val start = position
                while (position < xml.length && (xml[position].isLetterOrDigit() || xml[position] in "_:.-")) position++
                if (position == start) corrupt()
                return xml.substring(start, position)
            }

            private fun spaces() {
                while (position < xml.length && xml[position].isWhitespace()) position++
            }

            private fun found(marker: String, from: Int): Int = xml.indexOf(marker, from).takeIf { it >= 0 } ?: corrupt()

            /** The text between [start] and [end] with its entities read; an ampersand that starts none stays as it is. */
            private fun decoded(start: Int, end: Int): String {
                val raw = xml.substring(start, end)
                if ('&' !in raw) return raw
                return ENTITY.replace(raw) { match ->
                    val entity = match.groupValues[1]
                    NAMED[entity] ?: entity.drop(1)
                        .let { if (it.startsWith('x')) it.drop(1).toIntOrNull(16) else it.toIntOrNull() }
                        ?.takeIf { it in 1..0xFFFF }?.toChar()?.toString()
                        ?: match.value
                }
            }

            private fun corrupt(): Nothing = throw GuitarProException(GuitarProException.Reason.CORRUPT)
        }

        private val ENTITY = Regex("&(amp|lt|gt|quot|apos|#x?[0-9a-fA-F]{1,6});")
        private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'")
        private const val MAX_ELEMENTS = 1_500_000
        private const val MAX_DEPTH = 64
    }
}
