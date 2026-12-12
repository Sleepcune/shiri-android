package com.hubra.app.data

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.hubra.core.PaymentDrafts
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser

object BillFiles {
    private fun limited(input:InputStream,limit:Int):ByteArray {
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){
            val n=input.read(buffer)
            if(n<0)break
            require(out.size()+n<=limit){"文件过大，请缩短账单日期范围"}
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }
    fun load(context:Context,uri:Uri):PaymentDrafts.Preview {
        val bytes=context.contentResolver.openInputStream(uri)?.use { limited(it,8*1024*1024) } ?: error("文件无法读取")
        val rows=if(bytes.size>=2 && bytes[0]==80.toByte() && bytes[1]==75.toByte())xlsx(bytes)
            else {
                val utf=bytes.toString(Charsets.UTF_8)
                PaymentDrafts.csv(if('\uFFFD' in utf)bytes.toString(Charset.forName("GB18030")) else utf)
            }
        return PaymentDrafts.parse(rows)
    }
    private fun xlsx(data:ByteArray):List<List<String>> {
        val xml=mutableMapOf<String,ByteArray>()
        var budget=20*1024*1024
        ZipInputStream(data.inputStream()).use { zip ->
            while(true){
                val name=zip.nextEntry?.name ?: break
                val bytes=limited(zip,budget)
                budget-=bytes.size
                if(name=="xl/sharedStrings.xml" || name=="xl/worksheets/sheet1.xml") xml[name]=bytes
            }
        }
        val shared=mutableListOf<String>()
        val rows=mutableListOf<List<String>>()
        fun parse(bytes:ByteArray,strings:Boolean){
            val parser=Xml.newPullParser()
            parser.setInput(bytes.inputStream(),"UTF-8")
            var row=mutableListOf<String>()
            var type=""
            var col=0
            var text=StringBuilder()
            while(parser.eventType!=XmlPullParser.END_DOCUMENT){
                if(parser.eventType==XmlPullParser.START_TAG)when(parser.name){
                    "si" -> text=StringBuilder()
                    "row" -> row=mutableListOf()
                    "c" -> {
                        type=parser.getAttributeValue(null,"t").orEmpty()
                        val ref=parser.getAttributeValue(null,"r").orEmpty().takeWhile { it in 'A'..'Z' }
                        col=if(ref.isEmpty())row.size else ref.fold(0){n,c->n*26+(c-'A')+1}-1
                        require(col in 0..199){"账单列数超出范围"}
                        text=StringBuilder()
                    }
                    "t","v" -> text.append(parser.nextText())
                } else if(parser.eventType==XmlPullParser.END_TAG)when(parser.name){
                    "si" -> if(strings) shared.add(text.toString())
                    "c" -> {
                        while(row.size<=col) row.add("")
                        row[col]=if(type=="s") shared[text.toString().toInt()] else text.toString()
                    }
                    "row" -> { require(rows.size<30000){"请缩短账单导出范围"};rows.add(row) }
                }
                parser.next()
            }
        }
        xml["xl/sharedStrings.xml"]?.let { parse(it,true) }
        parse(xml["xl/worksheets/sheet1.xml"] ?: error("请解压后选择 XLSX 或 CSV 账单"),false)
        return rows
    }
}
