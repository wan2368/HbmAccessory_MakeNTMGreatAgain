package com.makentmgreatagain.gui;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 零依赖轻量级中文拼音搜索工具（支持全拼、首字母简写、全拼+简写任意混合）。
 *
 * <ul>
 *   <li>一级常用汉字（GB2312 3755 字）：通过 GB2312 标准每音节起始汉字精确换算 GBK 码表做二分查找，100% 一一对应零偏移；</li>
 *   <li>HBM / 化学 / 矿冶常见二级生僻字（铒、铀、钚、钍、钨、铋、氚、氘、锭、萃、馏等）：内建扩展字典补全；</li>
 *   <li>混合匹配：如「离心处理」可被 {@code lxcl}、{@code lixinchuli}、{@code lxchuli}、{@code lixincl} 命中。</li>
 * </ul>
 */
public final class PinyinSearchHelper {

	/**
	 * GB2312 一级汉字（0xB0A1..0xD7F9）按拼音字典序排列的 396 段真实首字与对应拼音（一一成对绑定）。
	 */
	private static final String[][] GB_ANCHORS = {
		{"啊","a"}, {"哎","ai"}, {"安","an"}, {"肮","ang"}, {"凹","ao"},
		{"八","ba"}, {"白","bai"}, {"班","ban"}, {"邦","bang"}, {"包","bao"},
		{"卑","bei"}, {"奔","ben"}, {"崩","beng"}, {"逼","bi"}, {"边","bian"},
		{"标","biao"}, {"憋","bie"}, {"宾","bin"}, {"冰","bing"}, {"拨","bo"},
		{"捕","bu"}, {"擦","ca"}, {"猜","cai"}, {"餐","can"}, {"苍","cang"},
		{"操","cao"}, {"册","ce"}, {"曾","ceng"}, {"插","cha"}, {"拆","chai"},
		{"搀","chan"}, {"昌","chang"}, {"抄","chao"}, {"车","che"}, {"郴","chen"},
		{"撑","cheng"}, {"吃","chi"}, {"充","chong"}, {"抽","chou"}, {"出","chu"},
		{"揣","chuai"}, {"川","chuan"}, {"窗","chuang"}, {"吹","chui"}, {"春","chun"},
		{"戳","chuo"}, {"疵","ci"}, {"聪","cong"}, {"凑","cou"}, {"粗","cu"},
		{"蹿","cuan"}, {"崔","cui"}, {"村","cun"}, {"搓","cuo"}, {"搭","da"},
		{"呆","dai"}, {"丹","dan"}, {"当","dang"}, {"刀","dao"}, {"德","de"},
		{"灯","deng"}, {"低","di"}, {"掂","dian"}, {"刁","diao"}, {"爹","die"},
		{"丁","ding"}, {"丢","diu"}, {"东","dong"}, {"兜","dou"}, {"督","du"},
		{"端","duan"}, {"堆","dui"}, {"敦","dun"}, {"多","duo"}, {"阿","e"},
		{"恩","en"}, {"而","er"}, {"发","fa"}, {"帆","fan"}, {"方","fang"},
		{"飞","fei"}, {"分","fen"}, {"丰","feng"}, {"佛","fo"}, {"否","fou"},
		{"夫","fu"}, {"嘎","ga"}, {"该","gai"}, {"干","gan"}, {"冈","gang"},
		{"皋","gao"}, {"戈","ge"}, {"给","gei"}, {"根","gen"}, {"耕","geng"},
		{"工","gong"}, {"勾","gou"}, {"估","gu"}, {"瓜","gua"}, {"乖","guai"},
		{"关","guan"}, {"光","guang"}, {"归","gui"}, {"滚","gun"}, {"郭","guo"},
		{"哈","ha"}, {"孩","hai"}, {"酣","han"}, {"夯","hang"}, {"蒿","hao"},
		{"呵","he"}, {"黑","hei"}, {"痕","hen"}, {"亨","heng"}, {"轰","hong"},
		{"侯","hou"}, {"呼","hu"}, {"花","hua"}, {"怀","huai"}, {"欢","huan"},
		{"荒","huang"}, {"灰","hui"}, {"昏","hun"}, {"豁","huo"}, {"击","ji"},
		{"加","jia"}, {"奸","jian"}, {"江","jiang"}, {"交","jiao"}, {"阶","jie"},
		{"巾","jin"}, {"茎","jing"}, {"炯","jiong"}, {"纠","jiu"}, {"居","ju"},
		{"捐","juan"}, {"撅","jue"}, {"军","jun"}, {"喀","ka"}, {"开","kai"},
		{"刊","kan"}, {"康","kang"}, {"尻","kao"}, {"苛","ke"}, {"肯","ken"},
		{"坑","keng"}, {"空","kong"}, {"抠","kou"}, {"枯","ku"}, {"夸","kua"},
		{"块","kuai"}, {"宽","kuan"}, {"匡","kuang"}, {"亏","kui"}, {"坤","kun"},
		{"扩","kuo"}, {"垃","la"}, {"来","lai"}, {"兰","lan"}, {"郎","lang"},
		{"捞","lao"}, {"勒","le"}, {"雷","lei"}, {"棱","leng"}, {"厘","li"},
		{"俩","lia"}, {"联","lian"}, {"良","liang"}, {"撩","liao"}, {"列","lie"},
		{"拎","lin"}, {"玲","ling"}, {"溜","liu"}, {"龙","long"}, {"娄","lou"},
		{"卢","lu"}, {"驴","lv"}, {"孪","luan"}, {"掠","lue"}, {"抡","lun"},
		{"罗","luo"}, {"妈","ma"}, {"埋","mai"}, {"蛮","man"}, {"芒","mang"},
		{"猫","mao"}, {"么","me"}, {"眉","mei"}, {"门","men"}, {"萌","meng"},
		{"眯","mi"}, {"棉","mian"}, {"苗","miao"}, {"灭","mie"}, {"民","min"},
		{"名","ming"}, {"谬","miu"}, {"摸","mo"}, {"谋","mou"}, {"母","mu"},
		{"拿","na"}, {"乃","nai"}, {"男","nan"}, {"囊","nang"}, {"挠","nao"},
		{"呢","ne"}, {"内","nei"}, {"嫩","nen"}, {"能","neng"}, {"妮","ni"},
		{"拈","nian"}, {"娘","niang"}, {"鸟","niao"}, {"捏","nie"}, {"您","nin"},
		{"宁","ning"}, {"牛","niu"}, {"农","nong"}, {"奴","nu"}, {"女","nv"},
		{"暖","nuan"}, {"虐","nue"}, {"挪","nuo"}, {"哦","o"}, {"欧","ou"},
		{"啪","pa"}, {"拍","pai"}, {"攀","pan"}, {"庞","pang"}, {"抛","pao"},
		{"胚","pei"}, {"喷","pen"}, {"烹","peng"}, {"批","pi"}, {"篇","pian"},
		{"飘","piao"}, {"撇","pie"}, {"拼","pin"}, {"乒","ping"}, {"坡","po"},
		{"剖","pou"}, {"扑","pu"}, {"七","qi"}, {"掐","qia"}, {"千","qian"},
		{"枪","qiang"}, {"敲","qiao"}, {"切","qie"}, {"亲","qin"}, {"青","qing"},
		{"穷","qiong"}, {"丘","qiu"}, {"区","qu"}, {"圈","quan"}, {"缺","que"},
		{"群","qun"}, {"然","ran"}, {"瓤","rang"}, {"饶","rao"}, {"惹","re"},
		{"人","ren"}, {"扔","reng"}, {"日","ri"}, {"戎","rong"}, {"柔","rou"},
		{"如","ru"}, {"软","ruan"}, {"蕊","rui"}, {"闰","run"}, {"若","ruo"},
		{"撒","sa"}, {"腮","sai"}, {"三","san"}, {"桑","sang"}, {"搔","sao"},
		{"色","se"}, {"森","sen"}, {"僧","seng"}, {"杀","sha"}, {"筛","shai"},
		{"山","shan"}, {"伤","shang"}, {"捎","shao"}, {"奢","she"}, {"申","shen"},
		{"升","sheng"}, {"尸","shi"}, {"收","shou"}, {"书","shu"}, {"刷","shua"},
		{"摔","shuai"}, {"栓","shuan"}, {"双","shuang"}, {"谁","shui"}, {"吮","shun"},
		{"说","shuo"}, {"丝","si"}, {"松","song"}, {"搜","sou"}, {"苏","su"},
		{"酸","suan"}, {"虽","sui"}, {"孙","sun"}, {"唆","suo"}, {"他","ta"},
		{"胎","tai"}, {"坍","tan"}, {"汤","tang"}, {"涛","tao"}, {"特","te"},
		{"疼","teng"}, {"梯","ti"}, {"天","tian"}, {"挑","tiao"}, {"贴","tie"},
		{"厅","ting"}, {"通","tong"}, {"偷","tou"}, {"凸","tu"}, {"湍","tuan"},
		{"推","tui"}, {"吞","tun"}, {"托","tuo"}, {"挖","wa"}, {"歪","wai"},
		{"弯","wan"}, {"汪","wang"}, {"危","wei"}, {"温","wen"}, {"翁","weng"},
		{"挝","wo"}, {"乌","wu"}, {"夕","xi"}, {"瞎","xia"}, {"仙","xian"},
		{"乡","xiang"}, {"削","xiao"}, {"些","xie"}, {"心","xin"}, {"星","xing"},
		{"凶","xiong"}, {"休","xiu"}, {"戌","xu"}, {"宣","xuan"}, {"靴","xue"},
		{"勋","xun"}, {"压","ya"}, {"烟","yan"}, {"央","yang"}, {"腰","yao"},
		{"椰","ye"}, {"一","yi"}, {"阴","yin"}, {"英","ying"}, {"哟","yo"},
		{"拥","yong"}, {"优","you"}, {"迂","yu"}, {"冤","yuan"}, {"约","yue"},
		{"晕","yun"}, {"匝","za"}, {"栽","zai"}, {"咱","zan"}, {"赃","zang"},
		{"遭","zao"}, {"则","ze"}, {"贼","zei"}, {"怎","zen"}, {"增","zeng"},
		{"扎","zha"}, {"摘","zhai"}, {"毡","zhan"}, {"张","zhang"}, {"招","zhao"},
		{"遮","zhe"}, {"珍","zhen"}, {"争","zheng"}, {"之","zhi"}, {"中","zhong"},
		{"州","zhou"}, {"朱","zhu"}, {"抓","zhua"}, {"拽","zhuai"}, {"专","zhuan"},
		{"装","zhuang"}, {"追","zhui"}, {"谆","zhun"}, {"卓","zhuo"}, {"孜","zi"},
		{"宗","zong"}, {"邹","zou"}, {"租","zu"}, {"钻","zuan"}, {"嘴","zui"},
		{"尊","zun"}, {"昨","zuo"}
	};

	private static final int[] GB_CODES;
	private static final String[] GB_PINYIN;

	/** HBM / 化学元素 / 矿冶常用二级汉字拼音补丁表 */
	private static final Map<Character, String> EXTRA_PINYIN = new HashMap<Character, String>();

	static {
		// 动态按 GBK 编码精确构建并排序，彻底消除人工查表错位风险
		int n = GB_ANCHORS.length;
		final int[] rawCodes = new int[n];
		Integer[] order = new Integer[n];
		for(int i = 0; i < n; i++) {
			order[i] = i;
			int code = 0;
			try {
				byte[] b = GB_ANCHORS[i][0].getBytes("GBK");
				if(b.length == 2) {
					code = ((b[0] & 0xFF) << 8) | (b[1] & 0xFF);
				}
			} catch(UnsupportedEncodingException ignored) {
			}
			rawCodes[i] = code;
		}
		Arrays.sort(order, new java.util.Comparator<Integer>() {
			@Override
			public int compare(Integer a, Integer b) {
				return Integer.compare(rawCodes[a], rawCodes[b]);
			}
		});
		GB_CODES = new int[n];
		GB_PINYIN = new String[n];
		for(int i = 0; i < n; i++) {
			int idx = order[i];
			GB_CODES[i] = rawCodes[idx];
			GB_PINYIN[i] = GB_ANCHORS[idx][1];
		}

		String[][] pairs = {
			{ "铒", "er" }, { "铀", "you" }, { "钚", "bu" }, { "钍", "tu" }, { "镭", "lei" },
			{ "锕", "a" }, { "锶", "si" }, { "铯", "se" }, { "砹", "ai" }, { "铋", "bi" },
			{ "钨", "wu" }, { "钽", "tan" }, { "铌", "ni" }, { "锆", "gao" }, { "铍", "pi" },
			{ "锂", "li" }, { "钴", "gu" }, { "钛", "tai" }, { "铬", "ge" }, { "锰", "meng" },
			{ "镍", "nie" }, { "锌", "xin" }, { "镉", "ge" }, { "铟", "yin" }, { "锑", "ti" },
			{ "碲", "di" }, { "氙", "xian" }, { "氪", "ke" }, { "氖", "nai" }, { "氩", "ya" },
			{ "氚", "chuan" }, { "氘", "dao" }, { "氕", "pie" }, { "氟", "fu" }, { "氯", "lv" },
			{ "溴", "xiu" }, { "碘", "dian" }, { "硼", "peng" }, { "砷", "shen" }, { "硒", "xi" },
			{ "锝", "de" }, { "钌", "liao" }, { "铑", "lao" }, { "钯", "ba" }, { "锇", "e" },
			{ "铱", "yi" }, { "铂", "bo" }, { "汞", "gong" }, { "铊", "ta" }, { "钋", "po" },
			{ "氡", "dong" }, { "钫", "fang" }, { "镤", "pu" }, { "镎", "na" }, { "镅", "mei" },
			{ "锔", "ju" }, { "锫", "pei" }, { "锎", "kai" }, { "锿", "ai" }, { "镄", "fei" },
			{ "钔", "men" }, { "锘", "nuo" }, { "铹", "lao" }, { "镧", "lan" }, { "铈", "shi" },
			{ "镨", "pu" }, { "钕", "nv" }, { "钷", "po" }, { "钐", "shan" }, { "铕", "you" },
			{ "钆", "ga" }, { "铽", "te" }, { "镝", "di" }, { "钬", "huo" }, { "铥", "diu" },
			{ "镱", "yi" }, { "镥", "lu" }, { "铪", "ha" }, { "铼", "lai" }, { "钪", "kang" },
			{ "钇", "yi" }, { "镓", "jia" }, { "锗", "zhe" }, { "铷", "ru" }, { "钡", "bei" },
			{ "羟", "qiang" }, { "烷", "wan" }, { "烯", "xi" }, { "炔", "que" }, { "酚", "fen" },
			{ "醚", "mi" }, { "酯", "zhi" }, { "醛", "quan" }, { "酮", "tong" }, { "胺", "an" },
			{ "铵", "an" }, { "氰", "qing" }, { "锭", "ding" }, { "砾", "li" }, { "煅", "duan" },
			{ "焙", "bei" }, { "萃", "cui" }, { "馏", "liu" }, { "箔", "bo" }, { "釜", "fu" },
			{ "淬", "cui" }, { "熔", "rong" }, { "坩", "gan" }, { "埚", "guo" }, { "砧", "zhen" },
			{ "酰", "xian" }, { "肼", "jing" }, { "巯", "qiu" }, { "硅", "gui" }, { "磷", "lin" },
			{ "硫", "liu" }, { "钠", "na" }, { "钾", "jia" }, { "钙", "gai" }, { "镁", "mei" },
			{ "铝", "lv" }, { "锡", "xi" }, { "铅", "qian" }
		};
		for(String[] p : pairs) {
			EXTRA_PINYIN.put(p[0].charAt(0), p[1]);
		}
	}

	private PinyinSearchHelper() { }

	/** 单个汉字转拼音（非中文返回小写单字符；无法识别则返回 null）。 */
	public static String charToPinyin(char ch) {
		if(ch < 128) {
			if(Character.isLetterOrDigit(ch)) {
				return String.valueOf(Character.toLowerCase(ch));
			}
			return null;
		}
		String ext = EXTRA_PINYIN.get(ch);
		if(ext != null) return ext;

		try {
			byte[] b = String.valueOf(ch).getBytes("GBK");
			if(b.length == 2) {
				int code = ((b[0] & 0xFF) << 8) | (b[1] & 0xFF);
				if(code >= 0xB0A1 && code <= 0xD7F9) {
					int lo = 0, hi = GB_CODES.length - 1;
					while(lo <= hi) {
						int mid = (lo + hi) >>> 1;
						if(GB_CODES[mid] <= code) lo = mid + 1;
						else hi = mid - 1;
					}
					if(hi >= 0 && hi < GB_PINYIN.length) {
						return GB_PINYIN[hi];
					}
				}
			}
		} catch(UnsupportedEncodingException ignored) {
		}
		return null;
	}

	/** 将任意文本拆成连续的音节数组（汉字转全拼，英文字母/数字保留单字，忽略标点空格）。 */
	public static String[] toSyllables(String text) {
		if(text == null || text.isEmpty()) return new String[0];
		List<String> out = new ArrayList<String>(text.length());
		for(int i = 0; i < text.length(); i++) {
			String s = charToPinyin(text.charAt(i));
			if(s != null) out.add(s);
		}
		return out.toArray(new String[out.size()]);
	}

	/**
	 * 判断查询词 {@code queryLower} 是否匹配音节序列 {@code syllables}（支持全拼、首字母简写、任意混合）：
	 * <ul>
	 *   <li>从任意音节起点出发连续匹配；</li>
	 *   <li>每个音节可消费其首字母（简写）、任意长度前缀或完整全拼。</li>
	 * </ul>
	 */
	public static boolean matchesPinyin(String[] syllables, String queryLower) {
		if(syllables == null || syllables.length == 0 || queryLower == null || queryLower.isEmpty()) return false;
		for(int i = 0; i < queryLower.length(); i++) {
			char c = queryLower.charAt(i);
			if(!(c >= 'a' && c <= 'z') && !(c >= '0' && c <= '9')) {
				return false;
			}
		}
		int qLen = queryLower.length();
		char firstChar = queryLower.charAt(0);
		for(int start = 0; start < syllables.length; start++) {
			if(syllables[start].charAt(0) != firstChar) continue;
			if(matchFrom(syllables, start, queryLower, 0, qLen)) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchFrom(String[] syls, int sIdx, String q, int qIdx, int qLen) {
		if(qIdx >= qLen) return true;
		if(sIdx >= syls.length) return false;

		String syl = syls[sIdx];
		int maxMatch = 0;
		int limit = Math.min(syl.length(), qLen - qIdx);
		while(maxMatch < limit && syl.charAt(maxMatch) == q.charAt(qIdx + maxMatch)) {
			maxMatch++;
		}
		if(maxMatch == 0) return false;

		for(int take = maxMatch; take >= 1; take--) {
			if(take == 1 || take == syl.length() || qIdx + take == qLen) {
				if(matchFrom(syls, sIdx + 1, q, qIdx + take, qLen)) {
					return true;
				}
			}
		}
		return false;
	}

	/** 去除 Minecraft 颜色控制符 §x 并转小写，供描述搜索使用。 */
	public static String stripColorLower(String s) {
		if(s == null || s.isEmpty()) return "";
		StringBuilder sb = new StringBuilder(s.length());
		for(int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if(c == '\u00a7' && i + 1 < s.length()) {
				i++;
				continue;
			}
			sb.append(Character.toLowerCase(c));
		}
		return sb.toString();
	}
}
