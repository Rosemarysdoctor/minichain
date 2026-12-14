#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
MiniChain 在线安全验证脚本
对运行中的网关（默认 http://localhost:8080）执行渗透式验证：
  1. 未带 token 访问受保护接口 -> 期望 401
  2. 垃圾 token（非 JWT）        -> 期望 401
  3. 伪造 unsigned JWT（payload 声称租户身份，无有效签名）-> 期望 401（审计 #2 回归）
  4. 白名单前缀绕过（/api/user/login-bypass，无 token）   -> 期望 401（审计 #13 回归）
  5. 登录获取合法 token          -> 期望 200 + token
  6. 合法 token 访问受保护接口   -> 期望 200（非 401/403）

仅使用标准库，无需 pip 安装依赖。
用法：
    python scripts/security_check.py [BASE_URL]
默认 BASE_URL = http://localhost:8080
"""

import base64
import json
import sys
import urllib.request
import urllib.error

BASE_URL = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080"
results = []


def http(method, path, token=None, body=None):
    url = BASE_URL + path
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, resp.read().decode("utf-8")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8")
    except Exception as e:
        return -1, str(e)


def report(name, ok, detail):
    results.append((name, ok, detail))
    print(("PASS " if ok else "FAIL ") + name + " | " + detail)


def b64url(s):
    return base64.urlsafe_b64encode(s.encode()).rstrip(b"=").decode()


def main():
    print("=" * 60)
    print("MiniChain Security Check  |  target: " + BASE_URL)
    print("=" * 60)

    # 0. 网关连通性
    code, _ = http("GET", "/api/user/login")
    if code == -1:
        print("无法连接网关 " + BASE_URL + "，请先启动服务（start.bat 或 scripts/start-backend.sh）")
        sys.exit(2)

    # 1. 未带 token 访问受保护接口
    code, body = http("GET", "/api/inventory/warehouse/list")
    report("1. 无 token 访问受保护接口 -> 401", code == 401,
           "http=" + str(code))

    # 2. 垃圾 token
    code, _ = http("GET", "/api/inventory/warehouse/list", token="this-is-not-a-jwt")
    report("2. 垃圾 token -> 401", code == 401, "http=" + str(code))

    # 3. 伪造 unsigned JWT（payload 声称 orgId=1，签名无效）
    header = b64url('{"alg":"HS256","typ":"JWT"}')
    payload = b64url('{"sub":"attacker","userId":1,"orgId":1,"userType":"OWNER"}')
    forged = header + "." + payload + ".fakesignature"
    code, _ = http("GET", "/api/inventory/warehouse/list", token=forged)
    report("3. 伪造 unsigned JWT（审计 #2 回归）-> 401", code == 401,
           "http=" + str(code))

    # 4. 白名单前缀绕过尝试
    code, _ = http("GET", "/api/user/login-bypass")
    report("4. 白名单前缀绕过 /api/user/login-bypass -> 401（审计 #13 回归）",
           code == 401, "http=" + str(code))

    # 5. 登录获取合法 token
    code, body = http("POST", "/api/user/login",
                      body={"username": "admin", "password": "admin123"})
    token = None
    try:
        data = json.loads(body).get("data") or {}
        token = data.get("token")
    except Exception:
        pass
    report("5. admin/admin123 登录成功并签发 token", code == 200 and bool(token),
           "http=" + str(code))

    # 6. 合法 token 访问受保护接口
    if token:
        code, _ = http("GET", "/api/inventory/warehouse/list", token=token)
        report("6. 合法 token 访问受保护接口 -> 200", code == 200,
               "http=" + str(code))
    else:
        report("6. 合法 token 访问受保护接口", False, "跳过（登录失败）")

    # 7. 下游服务直连检查（审计 #5：业务端口应对外不可达或拒绝）
    direct_ports = {8101: "user", 8102: "product", 8103: "purchase",
                    8104: "inventory", 8105: "report"}
    exposed = []
    for port, name in direct_ports.items():
        url = "http://localhost:" + str(port) + "/login"
        req = urllib.request.Request(url, method="GET")
        try:
            with urllib.request.urlopen(req, timeout=3):
                exposed.append(name + ":" + str(port))
        except urllib.error.HTTPError:
            # 有响应即视为可达（即使 404/405 也说明端口对外暴露）
            exposed.append(name + ":" + str(port) + "(reachable)")
        except Exception:
            pass
    report("7. 下游端口直连检查（应仅内网可达，审计 #5）",
           len(exposed) == 0,
           ("WARN 暴露: " + ", ".join(exposed)) if exposed else "全部不可直连或已受限")

    print("=" * 60)
    passed = sum(1 for _, ok, _ in results if ok)
    print("RESULT: %d/%d checks passed" % (passed, len(results)))
    sys.exit(0 if passed == len(results) else 1)


if __name__ == "__main__":
    main()
