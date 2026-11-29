package com.macro.mall.portal.ui;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.microsoft.playwright.options.WaitUntilState;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class CartCheckoutUiSteps {

    private static final int DEFAULT_TIMEOUT_MS = 20000;
    private static final long DEFAULT_PRODUCT_ID = 1L;
    private static final String DEFAULT_TOKEN_HEAD = "Bearer ";

    private String webBaseUrl;
    private String portalBaseUrl;
    private String memberUsername;
    private String memberPassword;
    private boolean headless = true;
    private int timeoutMs = DEFAULT_TIMEOUT_MS;
    private long productId = DEFAULT_PRODUCT_ID;

    private Playwright playwright;
    private Browser browser;
    private BrowserContext context;
    private Page page;

    @Before("@ui")
    public void resolveUiConfig() {
        webBaseUrl = firstNonBlank(System.getenv("WEB_BASE_URL"), System.getenv("MALL_APP_WEB_BASE_URL"), System.getProperty("web.baseUrl"));
        assertThat(webBaseUrl).as("未获取到 H5 站点地址：请配置 WEB_BASE_URL").isNotBlank();

        portalBaseUrl = firstNonBlank(System.getenv("PORTAL_BASE_URL"), System.getenv("BASE_URL"), System.getProperty("portal.baseUrl"));
        assertThat(portalBaseUrl).as("未获取到前台商城接口地址：请配置 PORTAL_BASE_URL（或 BASE_URL）").isNotBlank();

        memberUsername = firstNonBlank(System.getenv("MEMBER_USERNAME"), System.getenv("PORTAL_USERNAME"));
        memberPassword = firstNonBlank(System.getenv("MEMBER_PASSWORD"), System.getenv("PORTAL_PASSWORD"));
        assertThat(memberUsername).as("未获取到会员账号：请配置 MEMBER_USERNAME").isNotBlank();
        assertThat(memberPassword).as("未获取到会员密码：请配置 MEMBER_PASSWORD").isNotBlank();

        headless = !"false".equalsIgnoreCase(firstNonBlank(System.getenv("UI_HEADLESS"), "true"));
        timeoutMs = parseInt(firstNonBlank(System.getenv("UI_TIMEOUT_MS")), DEFAULT_TIMEOUT_MS);
        productId = parseLong(firstNonBlank(System.getenv("UI_PRODUCT_ID")), DEFAULT_PRODUCT_ID);
    }

    @After("@ui")
    public void closeBrowser(Scenario scenario) {
        try { if (context != null) context.close(); } catch (Exception ignored) { }
        try { if (browser != null) browser.close(); } catch (Exception ignored) { }
        try { if (playwright != null) playwright.close(); } catch (Exception ignored) { }
        page = null;
        context = null;
        browser = null;
        playwright = null;
    }

    @Given("H5 商城站点地址已配置")
    public void h5SiteConfigured() {
        assertThat(webBaseUrl).as("H5 站点地址 WEB_BASE_URL 未配置").isNotBlank();
    }

    @Given("会员账号的购物车与收货地址数据已准备")
    public void prepareMemberData() {
        String authorization = portalLogin();
        ensureDefaultAddress(authorization);
        ensureCartHasItem(authorization);
    }

    @When("打开商城登录页并输入会员账号密码登录")
    public void loginOnLoginPage() {
        Page p = page();
        p.navigate(trimTrailingSlash(webBaseUrl) + "/#/pages/public/login",
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        Locator usernameInput = firstVisible(p, "uni-input input.uni-input-input", "input.uni-input-input");
        usernameInput.fill(memberUsername);
        Locator passwordInput = firstVisible(p, "input[type='password']", "uni-input input.uni-input-input >> nth=1");
        passwordInput.fill(memberPassword);
        Locator loginButton = p.locator(".confirm-btn").first();
        waitForVisible(loginButton, "登录按钮");
        loginButton.click();
    }

    @Then("应登录成功并跳转到首页")
    public void loginSucceeded() {
        Page p = page();
        waitForUrlContains(p, "#/");
        assertThat(p.url()).as("登录成功后应回到首页").contains("#/");
    }

    @When("点击底部「购物车」标签页")
    public void clickCartTab() {
        Page p = page();
        Locator cartTab = p.locator(".uni-tabbar__item")
                .filter(new Locator.FilterOptions().setHasText("购物车"))
                .first();
        waitForVisible(cartTab, "底部「购物车」标签页");
        cartTab.click();
        waitForUrlContains(p, "#/pages/cart/cart");
    }

    @Then("购物车页应显示可结算商品")
    public void cartPageReady() {
        Page p = page();
        assertThat(p.url()).as("应进入购物车页").contains("#/pages/cart/cart");
        Locator cartItems = p.locator(".cart-item");
        waitForVisible(cartItems.first(), "购物车商品条目");
        assertThat(cartItems.count()).as("购物车商品条数应大于 0").isGreaterThan(0);
        Locator checkoutButton = p.locator(".action-section .confirm-btn").first();
        waitForVisible(checkoutButton, "「去结算」按钮");
        assertThat(checkoutButton.innerText()).as("购物车底部按钮文案").contains("去结算");
    }

    @When("在购物车页点击「去结算」")
    public void clickCheckout() {
        Page p = page();
        p.locator(".action-section .confirm-btn").first().click();
        waitForUrlContains(p, "#/pages/order/createOrder");
    }

    @Then("创建订单页应显示「提交订单」按钮且展示收货地址与商品")
    public void createOrderPageReady() {
        Page p = page();
        assertThat(p.url()).as("应进入创建订单页").contains("#/pages/order/createOrder");
        Locator submit = p.locator(".footer .submit").first();
        waitForVisible(submit, "「提交订单」按钮");
        assertThat(submit.innerText()).as("底部提交按钮文案").contains("提交订单");
        Locator receiver = p.locator(".address-section .name").first();
        waitForVisible(receiver, "收货人姓名");
        assertThat(receiver.innerText()).as("创建订单页应带出默认收货地址").isNotBlank();
        assertThat(p.locator(".goods-section .g-item").count()).as("创建订单页应展示结算商品").isGreaterThan(0);
    }

    @When("在创建订单页点击「提交订单」")
    public void clickSubmitOrder() {
        Page p = page();
        Locator submit = p.locator(".footer .submit").first();
        waitForVisible(submit, "「提交订单」按钮");
        submit.click();
    }

    @Then("应弹出「订单创建成功」提示")
    public void orderCreatedModalShown() {
        Page p = page();
        Locator modal = p.locator(".uni-modal").first();
        waitForVisible(modal, "下单结果弹窗");
        assertThat(modal.innerText()).as("下单结果弹窗文案").contains("订单创建成功");
        Locator cancel = modal.locator(".uni-modal__btn")
                .filter(new Locator.FilterOptions().setHasText("取消"))
                .first();
        if (cancel.count() > 0) {
            cancel.click();
            waitForUrlContains(p, "#/pages/order/order");
        }
    }

    private Page page() {
        if (page != null) {
            return page;
        }
        playwright = Playwright.create();
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                .setHeadless(headless)
                .setArgs(List.of("--disable-dev-shm-usage")));
        context = browser.newContext(new Browser.NewContextOptions()
                .setViewportSize(390, 844)
                .setLocale("zh-CN")
                .setIgnoreHTTPSErrors(true));
        page = context.newPage();
        page.setDefaultTimeout(timeoutMs);
        return page;
    }

    private Locator waitForVisible(Locator locator, String what) {
        try {
            locator.waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.VISIBLE)
                    .setTimeout((double) timeoutMs));
            return locator;
        } catch (PlaywrightException e) {
            throw new AssertionError("等待「" + what + "」出现超时；当前地址：" + currentUrl(), e);
        }
    }

    private Locator firstVisible(Page p, String... selectors) {
        for (String selector : selectors) {
            Locator locator = p.locator(selector).first();
            try {
                locator.waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.VISIBLE)
                        .setTimeout(1000d));
                return locator;
            } catch (PlaywrightException ignored) {
                // 继续尝试下一个候选选择器
            }
        }
        throw new AssertionError("未找到可见元素，候选选择器：" + String.join(" | ", selectors) + "；当前地址：" + p.url());
    }

    private void waitForUrlContains(Page p, String fragment) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (p.url().contains(fragment)) {
                return;
            }
            p.waitForTimeout(200);
        }
        throw new AssertionError("等待页面跳转到包含「" + fragment + "」超时；当前地址：" + p.url());
    }

    private String currentUrl() {
        return page != null ? page.url() : "";
    }

    private String portalLogin() {
        Response response = RestAssured.given()
                .baseUri(trimTrailingSlash(portalBaseUrl))
                .contentType(ContentType.URLENC)
                .formParam("username", memberUsername)
                .formParam("password", memberPassword)
                .post("/sso/login");
        assertThat(response.statusCode()).as("会员登录接口 HTTP 状态，响应：%s", response.asString()).isEqualTo(200);
        JsonPath json = response.jsonPath();
        assertThat((Object) json.get("code")).as("会员登录业务码，响应：%s", response.asString()).isEqualTo(200);
        Object data = json.get("data");
        assertThat(data).as("登录响应 data 为空，响应：%s", response.asString()).isNotNull();
        if (data instanceof Map) {
            Map<?, ?> dataMap = (Map<?, ?>) data;
            Object token = dataMap.get("token");
            assertThat(token).as("登录响应 data.token 为空，响应：%s", response.asString()).isNotNull();
            return withTokenHead(String.valueOf(token), dataMap.get("tokenHead"));
        }
        return withTokenHead(String.valueOf(data), null);
    }

    private static String withTokenHead(String token, Object tokenHeadFromResponse) {
        String raw = token == null ? "" : token.trim();
        if (raw.startsWith(DEFAULT_TOKEN_HEAD.trim())) {
            return raw;
        }
        String head = tokenHeadFromResponse == null || String.valueOf(tokenHeadFromResponse).isBlank()
                ? DEFAULT_TOKEN_HEAD
                : String.valueOf(tokenHeadFromResponse);
        return head + raw;
    }

    private void assertAuthorized(Response response, String what) {
        int status = response.statusCode();
        Integer bodyCode = null;
        try {
            bodyCode = response.jsonPath().getInt("code");
        } catch (RuntimeException ignored) {
            // 响应体非 JSON 时只按 HTTP 状态判断
        }
        boolean unauthorized = status == 401 || status == 403
                || (bodyCode != null && (bodyCode == 401 || bodyCode == 403));
        assertThat(unauthorized).as("%s 返回未认证（HTTP %s，响应：%s）", what, status, response.asString()).isFalse();
    }

    private void ensureDefaultAddress(String authorization) {
        Response listResponse = RestAssured.given()
                .baseUri(trimTrailingSlash(portalBaseUrl))
                .header("Authorization", authorization)
                .get("/member/address/list");
        assertAuthorized(listResponse, "收货地址列表接口 /member/address/list");
        for (Map<String, Object> address : readList(listResponse.jsonPath(), "data")) {
            Object defaultStatus = address.get("defaultStatus");
            if (defaultStatus instanceof Number && ((Number) defaultStatus).intValue() == 1) {
                return;
            }
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "自动化收货人");
        body.put("phoneNumber", "13800138000");
        body.put("defaultStatus", 1);
        body.put("province", "广东省");
        body.put("city", "深圳市");
        body.put("region", "南山区");
        body.put("detailAddress", "科技园自动化测试地址 1 号");

        Response addResponse = RestAssured.given()
                .baseUri(trimTrailingSlash(portalBaseUrl))
                .header("Authorization", authorization)
                .contentType(ContentType.JSON)
                .body(body)
                .post("/member/address/add");
        assertThat((Object) addResponse.jsonPath().get("code")).as("准备默认收货地址失败，响应：%s", addResponse.asString()).isEqualTo(200);
    }

    private void ensureCartHasItem(String authorization) {
        Response listResponse = RestAssured.given()
                .baseUri(trimTrailingSlash(portalBaseUrl))
                .header("Authorization", authorization)
                .get("/cart/list");
        assertAuthorized(listResponse, "购物车列表接口 /cart/list");
        if (!readList(listResponse.jsonPath(), "data").isEmpty()) {
            return;
        }

        Response productResponse = RestAssured.given()
                .baseUri(trimTrailingSlash(portalBaseUrl))
                .header("Authorization", authorization)
                .get("/cart/getProduct/{productId}", productId);
        Object skuId = firstSkuId(productResponse.jsonPath());
        assertThat((Object) skuId).as("未从 /cart/getProduct/%s 解析到 skuId，响应：%s", productId, productResponse.asString()).isNotNull();

        Map<String, Object> item = new LinkedHashMap<>();
        item.put("productId", productId);
        item.put("productSkuId", skuId);
        item.put("quantity", 1);
        item.put("productAttr", "[]");

        Response addResponse = RestAssured.given()
                .baseUri(trimTrailingSlash(portalBaseUrl))
                .header("Authorization", authorization)
                .contentType(ContentType.JSON)
                .body(item)
                .post("/cart/add");
        assertThat((Object) addResponse.jsonPath().get("code")).as("准备购物车失败，响应：%s", addResponse.asString()).isEqualTo(200);
    }

    private Object firstSkuId(JsonPath json) {
        Object id = json.get("data.skuStockList[0].id");
        if (id == null) {
            id = json.get("data.skuStockList[0].skuId");
        }
        return id;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> readList(JsonPath json, String path) {
        try {
            List<Map<String, Object>> list = json.getList(path);
            return list == null ? List.of() : list;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private static int parseInt(String value, int defaultValue) {
        try {
            return value == null || value.isBlank() ? defaultValue : Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static long parseLong(String value, long defaultValue) {
        try {
            return value == null || value.isBlank() ? defaultValue : Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static String trimTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        String result = url;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}