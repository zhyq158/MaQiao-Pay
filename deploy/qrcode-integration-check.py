"""Run only against the isolated FastPay QR verification containers (no real payments)."""
import hashlib
import json
import time
import urllib.request
import urllib.error

BASE = "http://fastpay-qrcode-check-api:7001/fastpay-server/api"
checks = 0


def request(method, path, body=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, data=None if body is None else json.dumps(body).encode(), headers=headers, method=method)
    try:
        response = urllib.request.urlopen(req, timeout=15)
    except urllib.error.HTTPError as error:
        response = error
    return json.load(response)


def check(condition, label):
    global checks
    assert condition, label
    checks += 1
    print("PASS:", label, flush=True)


for attempt in range(60):
    try:
        login = request("POST", "/merchant/login", {"username": "qrcheck", "password": "QrCheckOnly20261127"})
        if login["code"] == 200:
            break
    except (OSError, ValueError):
        pass
    time.sleep(1)
else:
    raise RuntimeError("Isolated API did not start")
token = login["data"]["token"]
check(True, "isolated merchant login")


def upload(kind="NORMAL", amount=None, **overrides):
    body = {"shopId": 12, "channelId": 1, "payType": "wxpay", "qrcodeType": kind,
            "fixedAmount": amount, "qrcodeUrl": "wxp://isolated-" + kind.lower(), "qrcodeName": "isolated fixture"}
    body.update(overrides)
    return request("POST", "/merchant/qrcode", body, token)


legacy = request("GET", "/merchant/qrcode/page?qrcodeType=NORMAL", token=token)
check(legacy["code"] == 200 and legacy["data"]["records"][0]["fixedAmount"] is None,
      "migration preserves legacy normal code")
normal = upload()
check(normal["code"] == 200 and normal["data"]["qrcodeType"] == "NORMAL", "normal upload")
fixed = upload("FIXED", "0.01")
check(fixed["code"] == 200 and float(fixed["data"]["fixedAmount"]) == 0.01, "fixed upload persisted")
for value in (None, "0", "-1", "0.001", "100000000.00"):
    check(upload("FIXED", value)["code"] != 200, "invalid fixed amount rejected: " + str(value))
check(upload("NORMAL", "1.00")["code"] != 200, "normal code cannot carry configured amount")
check(upload("UNKNOWN")["code"] != 200, "unknown type rejected")
check(upload("FIXED", "0.01", shopId=99)["code"] != 200, "foreign shop upload rejected")
check(upload("FIXED", "0.01", channelId=99)["code"] != 200, "foreign channel upload rejected")
check(upload(qrcodeUrl=" ")["code"] != 200, "empty QR payload rejected")
listed = request("GET", "/merchant/qrcode/page?shopId=12&qrcodeType=FIXED&size=1", token=token)
check(listed["code"] == 200 and listed["data"]["total"] == 1 and len(listed["data"]["records"]) == 1
      and listed["data"]["records"][0]["qrcodeType"] == "FIXED", "fixed list filtered before pagination")


def order(amount, shop="SHOP_CHECK", pay_type="wxpay"):
    fields = {"merchantNo": "M_CHECK", "outTradeNo": "QR_" + str(time.time_ns()), "shopNo": shop,
              "payType": pay_type, "amount": amount, "subject": "isolated no-payment test", "timestamp": int(time.time())}
    plain = "&".join(key + "=" + str(fields[key]) for key in sorted(fields)) + "&key=isolated-fixture-secret"
    fields["sign"] = hashlib.md5(plain.encode()).hexdigest().upper()
    return request("POST", "/pay/create", fields)


result = order("0.01")
check(result["code"] == 200 and result["data"]["qrcodeUrl"] == "wxp://isolated-fixed", "exact fixed amount wins over normal")
info = request("GET", "/pay/page/" + result["data"]["orderNo"])
check(info["code"] == 200 and info["data"]["qrcodeType"] == "FIXED", "payment page receives fixed-code type")
fallback = order("2.00")
check(fallback["code"] == 200 and fallback["data"]["qrcodeUrl"] == "wxp://isolated-normal", "different amount uses only normal fallback")
check(order("0.01", "FOREIGN_SHOP")["code"] != 200, "foreign shop order rejected")
check(order("0.01", pay_type="alipay")["code"] != 200, "no cross-payment-type selection")
edit = dict(fixed["data"], shopId=12, channelId=1, fixedAmount="2.00")
check(request("PUT", "/merchant/qrcode/" + str(fixed["data"]["id"]), edit, token)["code"] != 200,
      "existing fixed amount cannot be changed")
edit["fixedAmount"] = "0.01"
edit["qrcodeName"] = "same amount edited"
check(request("PUT", "/merchant/qrcode/" + str(fixed["data"]["id"]), edit, token)["code"] == 200,
      "same amount metadata edit remains compatible")
request("PUT", "/merchant/qrcode/" + str(fixed["data"]["id"]) + "/status?status=0", token=token)
check(order("0.01")["code"] == 409, "replacing a QR does not reuse an active same-amount payment window")
check(order("0.02")["data"]["qrcodeUrl"] == "wxp://isolated-normal", "disabled fixed code excluded; other amounts use normal fallback")
normal_list = request("GET", "/merchant/qrcode/page?shopId=12&qrcodeType=NORMAL", token=token)
for record in normal_list["data"]["records"]:
    request("PUT", "/merchant/qrcode/" + str(record["id"]) + "/status?status=0", token=token)
check(order("3.00")["code"] != 200, "no mismatched fixed code when normal fallback unavailable")
print("INTEGRATION PASSED:", checks, "checks; no payment notification sent", flush=True)
