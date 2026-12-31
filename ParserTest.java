package com.autobook.diagnostic;
public final class ParserTest {
    static void check(String message, String state, String amount, String currency) {
        Parser.Result r = Parser.parse(message);
        if (!r.state.equals(state) || !r.amount.equals(amount) || !r.currency.equals(currency))
            throw new AssertionError(message + " -> " + r.state + " / " + r.currency + " / " + r.amount);
    }
    public static void main(String[] args) {
        check("信用卡末四碼 1234 消費 NT$ 350 元，商店：測試超商。", "MATCH", "350", "TWD");
        check("交易金額新臺幣1,250元", "MATCH", "1250", "TWD");
        check("信用卡刷卡 USD 12.30", "MATCH", "12.3", "USD");
        check("交易 JPY 3,500", "MATCH", "3500", "JPY");
        check("付款金額：350元", "MATCH", "350", "TWD");
        check("您的交易驗證碼：114514，金額NT$350", "IGNORE", "", "");
        check("信用卡交易失敗 NT$350", "REVIEW", "", "");
        check("交易退款 NT$350", "REVIEW", "", "");
        check("交易原幣JPY 1000，折合TWD 215", "REVIEW", "", "");
        check("信用卡刷卡通知", "REVIEW", "", "");
        check("歡迎登入網路銀行", "OTHER", "", "");
        check("刷卡 NT$123,4", "REVIEW", "", "");
        Parser.Result r = Parser.parse("信用卡末四碼 1234 消費 NT$ 350 元，商店：測試超商。");
        if (!r.merchant.equals("測試超商") || !r.last4.equals("1234")) throw new AssertionError("Merchant/card");
        System.out.println("PASS: 13 parser checks");
    }
}
