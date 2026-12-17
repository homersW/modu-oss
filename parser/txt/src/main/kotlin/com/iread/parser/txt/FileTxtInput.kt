package com.iread.parser.txt

import java.io.File
import java.io.FileInputStream
import java.io.InputStream

class FileTxtInput(private val file: File) : TxtInput {

    override val sizeBytes: Long get() = file.length()

    override val displayName: String get() = file.name

    override fun openStream(): InputStream = FileInputStream(file)

    companion object {
        fun of(path: String): FileTxtInput = FileTxtInput(File(path))
    }
}
