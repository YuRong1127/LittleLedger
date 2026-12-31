package com.autobook.diagnostic;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conservative, offline diagnostic parser. A match is not a settled bank transaction. */
final class Parser {
    static final String CURRENCY = "(?:新[臺台]幣|[臺台]幣|TWD|NT\\$|NTD|JPY|日[圓元幣]|USD|美[金元幣]|EUR|歐元|HKD|港幣|KRW|韓[元幣]|CNY|人民幣|RMB|SGD|新加坡幣)";
    static final String NUMBER = "([0-9]+(?:,[0-9]{3})*(?:\\.[0-9]{1,2})?)";
    static final Pattern PREFIX = Pattern.compile("(" + CURRENCY + ")\\s*[:：]?\\s*" + NUMBER + "(?!\\d|[.,]\\d)", Pattern.CASE_INSENSITIVE);
    static final Pattern SUFFIX = Pattern.compile("(?<![\\d.,])" + NUMBER + "\\s*(" + CURRENCY + "|元)(?![\\d])", Pattern.CASE_INSENSITIVE);
    static final Pattern PURCHASE = Pattern.compile("消費|刷卡|交易|購物|扣款|付款|purchase|paid|transaction", Pattern.CASE_INSENSITIVE);
    static final Pattern SENSITIVE = Pattern.compile("驗證碼|認證碼|一次性密碼|動態密碼|OTP|verification code|one.time (?:code|password)|安全碼", Pattern.CASE_INSENSITIVE);
    static final Pattern EXCLUDED = Pattern.compile("取消|退款|退刷|失敗|未成功|拒絕|未完成|繳款|帳單|應繳|可用額度|剩餘額度|預借現金|refund|revers(?:al|ed)|declined|failed|statement", Pattern.CASE_INSENSITIVE);
    static final Pattern CARD = Pattern.compile("(?:末四碼|末4碼|末碼|卡號(?:末四碼|末4碼)?|ending(?: in)?|\\*{2,})\\s*[:：* ]*([0-9]{4})(?![0-9])", Pattern.CASE_INSENSITIVE);
    static final Pattern MERCHANT = Pattern.compile("(?:商店(?:名稱)?|商家(?:名稱)?|特店(?:名稱)?|消費地點|merchant)\\s*[:：]\\s*([^\\n\\r；;，,。]{1,60})", Pattern.CASE_INSENSITIVE);

    static final class Result {
        final String state, amount, currency, merchant, last4;
        Result(String state, String amount, String currency, String merchant, String last4) {
            this.state = state; this.amount = amount; this.currency = currency;
            this.merchant = merchant; this.last4 = last4;
        }
    }
    static String canonical(String raw) {
        String s = raw.toUpperCase(java.util.Locale.ROOT);
        if (s.contains("臺") || s.contains("台") || s.equals("元") || s.startsWith("NT") || s.equals("TWD")) return "TWD";
        if (s.startsWith("日") || s.equals("JPY")) return "JPY";
        if (s.startsWith("美") || s.equals("USD")) return "USD";
        if (s.equals("EUR") || s.equals("歐元")) return "EUR";
        if (s.equals("HKD") || s.equals("港幣")) return "HKD";
        if (s.equals("KRW") || s.startsWith("韓")) return "KRW";
        if (s.equals("CNY") || s.equals("RMB") || s.equals("人民幣")) return "CNY";
        if (s.equals("SGD") || s.equals("新加坡幣")) return "SGD";
        return s;
    }
    private static void add(LinkedHashSet<String> candidates, String amount, String currency) {
        try {
            BigDecimal n = new BigDecimal(amount.replace(",", "")).stripTrailingZeros();
            if (n.signum() > 0 && n.compareTo(new BigDecimal("1000000000")) < 0)
                candidates.add(canonical(currency) + "|" + n.toPlainString());
        } catch (NumberFormatException ignored) {}
    }
    static Result parse(String raw) {
        String s = Normalizer.normalize(raw == null ? "" : raw, Normalizer.Form.NFKC);
        if (SENSITIVE.matcher(s).find()) return new Result("IGNORE", "", "", "", "");
        if (EXCLUDED.matcher(s).find()) return new Result(PURCHASE.matcher(s).find() ? "REVIEW" : "OTHER", "", "", "", "");
        if (!PURCHASE.matcher(s).find()) return new Result("OTHER", "", "", "", "");
        LinkedHashSet<String> candidates = new LinkedHashSet<>();
        Matcher p = PREFIX.matcher(s);
        while (p.find()) add(candidates, p.group(2), p.group(1));
        Matcher q = SUFFIX.matcher(s);
        while (q.find()) {
            // Example NT$350元: suffix agrees; USD 10元 is ambiguous and stays in review.
            add(candidates, q.group(1), q.group(2));
        }
        if (candidates.size() != 1) return new Result("REVIEW", "", "", "", "");
        String value = candidates.iterator().next();
        int split = value.indexOf('|');
        Matcher m = MERCHANT.matcher(s);
        String merchant = m.find() ? m.group(1).trim() : "";
        if (merchant.matches(".*[0-9][0-9 *-]{7,}.*") || SENSITIVE.matcher(merchant).find() ||
            merchant.contains("卡號") || merchant.contains("金額") || merchant.contains("交易時間") ||
            merchant.contains("http")) merchant = "";
        Matcher c = CARD.matcher(s);
        String card = c.find() ? c.group(1) : "";
        return new Result("MATCH", value.substring(split + 1), value.substring(0, split), merchant, card);
    }
}
