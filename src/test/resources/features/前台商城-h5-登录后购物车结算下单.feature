Feature: 前台商城 H5 登录后购物车结算下单
  前台商城 H5（mall-app-web，uni-app Vue3）真实用户主流程：登录 → 点击底部「购物车」标签页 → 去结算 → 提交订单。

  Background:
    Given H5 商城站点地址已配置
    And 会员账号的购物车与收货地址数据已准备

  @P0 @ui @smoke @checkout
  Scenario: 登录后从购物车结算并提交订单
    When 打开商城登录页并输入会员账号密码登录
    Then 应登录成功并跳转到首页
    When 点击底部「购物车」标签页
    Then 购物车页应显示可结算商品
    When 在购物车页点击「去结算」
    Then 创建订单页应显示「提交订单」按钮且展示收货地址与商品
    When 在创建订单页点击「提交订单」
    Then 应弹出「订单创建成功」提示