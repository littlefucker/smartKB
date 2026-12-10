package com.smartkb.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/*
 * ═══ Chunker —— 切块算法（你的手写点 ⭐⭐⭐）═══
 *
 * 职责：把一篇长文档切成带重叠的小块。
 * RAG 为什么要切块：
 *   ① 向量是对"一整段意思"的压缩——块太长，一个向量表示不清，检索精度暴跌
 *   ② 大模型上下文有限，检索回来拼进提示词的资料必须够小
 * 为什么要重叠（overlap）：
 *   固定长度硬切会把句子拦腰斩断——关键句恰好在边界上时，两个块各拿半句，
 *   检索到哪半句意思都不完整。相邻块重叠 50 字，边界句子至少在一个块里是全尸。
 *
 * ═══ 手写任务 ═══
 *
 * 方法：chunk(String text) → List<String>
 * 规则（yml 里可调的两个参数已注入）：
 *   每块最多 size 个字符（300）
 *   相邻块重叠 overlap 个字符（50）
 *   即：第 n 块从 n*(size-overlap) 开始，取 size 个字符（结尾不足则取到底）
 *
 *   图示（size=10, overlap=3，用文字演示）：
 *   文档：  A B C D E F G H I J K L M N ...
 *   块1：   [A B C D E F G H I J]        下标 0~9
 *   块2：      [H I J K L M N O P Q]     下标 7~16   ← 从 7=10-3 开始，和块1重叠 H I J
 *   块3：         [O P Q R S T U V W X]  下标 14~23
 *   ...
 *
 * 提示（都是你已会的）：
 *   ① String.substring(起点, 终点) —— 取子串，含起点不含终点
 *   ② Math.min(起点 + size, text.length()) —— 防越界：最后一块取到底就收
 *   ③ 最后一块可能不足 size 长，正常，收尾
 *   ④ 空文档/空白文档返回空 List
 *
 * 和 LeetCode 438 的亲缘（昨天你练的就是今天这题）：
 *   定长滑窗：窗口大小固定 size，每次右移 (size-overlap) 步——
 *   "滑窗"滑动窗口，"步长"就是你 left++ 换成了 left += (size-overlap)
 *   区别：438 窗口滑 1 格、算计数；这里窗口滑一大步、截子串
 *
 * 验收（写完自查，可以先在 main 里跑一下）：
 *   chunk("abcdefghij", size=10, overlap=3) → ["abcdefghij"]                    （不超一块不用切）
 *   chunk("abcdefghijklmnop", size=10, overlap=3) → 2 块：[0..9] 和 [7..15]     （"p"不足补齐）
 *   chunk("", ...) → []
 *
 *   手动验收法：写个临时 main 或 @Test，打印每块的起点下标和内容，肉眼对图示。
 */
@Service
public class Chunker {

    @Value("${smartkb.chunk.size}")
    private int size;

    @Value("${smartkb.chunk.overlap}")
    private int overlap;

    public List<String> chunk(String text) {
        List<String> chunks = new ArrayList<>();
        // TODO ⭐⭐⭐ 手写：滑动切块（提示在类头注释，答案自己算——纸笔先算 "abcdefghijklmnop" size=10 overlap=3）
        //      ① 空文档直接 return chunks（验收用例3）
        //      ② 步长 step = size - overlap
        //      ③ for (int start = 0; start < text.length(); start += step)
        //         每轮 end = Math.min(start + size, text.length())
        //         chunks.add(text.substring(start, end))
        if(text.length()==0){return chunks;}
        int start =0;
        while(start +size<text.length()){
            chunks.add(text.substring(start, start +size));
            start +=size-overlap;
        }
        chunks.add(text.substring(start,text.length()));
        return chunks;
    }
}
