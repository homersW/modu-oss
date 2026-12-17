package com.iread.app.import

import com.iread.parser.txt.TxtInput
import java.io.InputStream

internal class SingleUseTxtInput(
    private val stream: InputStream,
    override val sizeBytes: Long,
    override val displayName: String,
) : TxtInput {

    private var taken = false

    override fun openStream(): InputStream {
        check(!taken) { "TxtInput 是一次性输入：需要重复读取请重新构造输入源" }
        taken = true
        return stream
    }
}
