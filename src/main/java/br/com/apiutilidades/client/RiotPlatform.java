package br.com.apiutilidades.client;

public enum RiotPlatform {
    BR1("americas"), LA1("americas"), LA2("americas"), NA1("americas"),
    EUN1("europe"), EUW1("europe"), TR1("europe"), RU("europe"),
    JP1("asia"), KR("asia"),
    OC1("sea"), PH2("sea"), SG2("sea"), TH2("sea"), TW2("sea"), VN2("sea");

    private final String region;

    RiotPlatform(String region) {
        this.region = region;
    }

    public String region() {
        return region;
    }
}
