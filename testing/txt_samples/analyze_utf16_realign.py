

import re
import sys

WINDOW = 16
MARGIN = 1

HIGH_FREQ = set(
    "的一是不了在人有我他这中大为上个国到以说时要就出会可也对生能而子那得于着下自之年过发后作里用道行"
    "所然家种事成方多经么去法学如都同现当没动面起看定天分还进好小部其些主样理心她本前开但因只从想"
    "实日军者意无力它与长把机十民第公此已工使情明性知全三又关点正业外将两高间由问很最重并物手应战"
    "向头文体政美相见被利什二等产或新己制身果加西斯月话合回特代内信表化老给世位次度门任常先海通教"
    "儿原东声提立及比员解水名真论处走义各入几口认条平系气题活尔更别打女变四神总何电数安少报才结反"
    "受目太量再感建务做接必场件计管期市直德资命山金指克许统区保至队形社便空决治展马科司五基眼书非"
    "则听白却界达光放强即像难且权思王象完设式色路记南品住告类求据程北边死张该交规万取拉格望觉术领"
    "共确传师观清今切院让识候带导争运笑飞风步改收根干造言联持组每济车亲极林服快办议往元英士证近失"
    "转夫令准布始怎呢存未远叫台单影具罗字爱击流备兵连调深商算质团集百需价花党华城石级整府离况亚请"
    "技际约示复病息究线似官火断精满支视消越器容照须九增研写称企八功吗包片史委乎查轻易早曾除农找装"
    "广显吧阿李标谈吃图念六引历首医局突专费号尽另周较注语仅考落青随选列武红响虽推势参希古众构房半"
    "节土投某案黑维革划敌致陈律足态护七兴派孩验责营星够章音跟志底站严巴例防族供效续施留讲型料终答"
    "紧黄绝奇察母京段依批群项故按河米围江织害斗双境客纪采举杀攻父苏密低朝友诉止细愿千值仍男钱破网"
)


def is_cjk(u):
    return 0x4E00 <= u <= 0x9FFF


def hit(unit, merged=False):
    """单码元「像中文正文」的得分。"""
    if unit in (0x0D, 0x0A, 0x09):
        return 2
    if unit < 0:
        return 0
    if merged and is_cjk(unit):
        return 1
    if chr(unit) in HIGH_FREQ:
        return 2
    if 0x3001 <= unit <= 0x303F or 0xFF01 <= unit <= 0xFF5E:
        return 1
    if 0x20 <= unit <= 0x7E or 0x2010 <= unit <= 0x201F:
        return 1
    return 0


def decode(d, verbose=False):
    n = len(d)
    pos = [2 if d[:2] == b"\xff\xfe" else 0]
    out = []
    stats = {"a": 0, "b": 0, "c": 0}

    def score(from_off):
        """返回 (命中数, 可评分码元数)。窗口止于行尾：否则位移候选会借用下一行的正文得分。"""
        hits = 0
        count = 0
        i = pos[0] + from_off
        while count < WINDOW and i + 1 < n:
            if d[i] in (0x0D, 0x0A):
                break
            hits += hit(d[i] | (d[i + 1] << 8))
            i += 2
            count += 1
        return hits, count

    while pos[0] < n:
        b0 = d[pos[0]]
        if b0 in (0x0D, 0x0A):
            last_newline = -1
            last_byte = -1
            while pos[0] < n and d[pos[0]] in (0x0D, 0x0A):
                p = pos[0]
                width = 2 if (p + 1 < n and d[p + 1] == 0) else 1
                last_newline = d[p]
                out.append("\r" if d[p] == 0x0D else "\n")
                last_byte = d[p + width - 1]
                pos[0] += width
            sa, ca = score(0)
            if ca >= 3 and sa >= ca * 2:
                stats["a"] += 1
                continue
            sb, _ = score(1)
            merged_value = -1
            best_hit = -1
            if last_newline >= 0 and pos[0] < n:
                high = d[pos[0]] << 8
                for low in (last_newline, last_byte):
                    if low < 0:
                        continue
                    candidate = high | low
                    score_hit = hit(candidate, merged=True)
                    if score_hit > best_hit:
                        best_hit, merged_value = score_hit, candidate
            sc = best_hit + sb if merged_value >= 0 else -1
            if sc > sa + MARGIN:
                out.append(chr(merged_value))
                pos[0] += 1
                stats["c"] += 1
            elif sb > sa + MARGIN:
                pos[0] += 1
                stats["b"] += 1
            else:
                stats["a"] += 1
        else:
            if pos[0] + 1 >= n:
                break
            out.append(chr(d[pos[0]] | (d[pos[0] + 1] << 8)))
            pos[0] += 2
    if verbose:
        print("  候选统计", stats)
    return "".join(out)


def normalize(text):
    return text.replace("\r\n", "\n").replace("\r", "\n")


RE_CHAPTER = re.compile(
    r"^\s{0,6}(第\s*[0-9零一二三四五六七八九十百千万两〇]+\s*[章回节篇集])(?![0-9])"
)


def readable(ch):
    cp = ord(ch)
    return (
        is_cjk(cp)
        or 0x3001 <= cp <= 0x303F
        or 0xFF01 <= cp <= 0xFF5E
        or ch in "\n\r\t "
        or 0x20 <= cp <= 0x7E
        or 0x2010 <= cp <= 0x201F
    )


def main():
    for path in sys.argv[1:]:
        d = open(path, "rb").read()
        t = decode(d, verbose=True)
        norm = normalize(t)
        bad = sum(1 for ch in t if not readable(ch))
        hits = [line for line in norm.split("\n") if RE_CHAPTER.match(line)]
        print(
            f"{path}\n  字符 {len(t)}  异常 {bad} ({bad / max(1, len(t)) * 100:.2f}%)  "
            f"章节 {len(hits)}  首 {hits[0][:10] if hits else '-'}  末 {hits[-1][:10] if hits else '-'}"
        )


if __name__ == "__main__":
    main()
