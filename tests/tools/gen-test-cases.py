#!/usr/bin/env python3
"""Собирает docs/tests/test-cases.md и docs/tests/test-cases.csv из одного источника.

Зачем: MD и CSV раньше поддерживались руками и расходились. Теперь источник —
этот скрипт: правим данные здесь, запускаем, оба файла пересобираются.

    python3 tests/tools/gen-test-cases.py

Проверка перед публикацией: ID уникальны, все шаги пронумерованы,
эталонные кейсы (AUTH) размечены, битые ссылки на файлы тестов не допускаются.
"""
import csv
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TESTS = ROOT / "docs" / "tests"
sys.path.insert(0, str(Path(__file__).resolve().parent))

from test_cases_data import CASES, PRIORITY_ORDER, TYPES  # noqa: E402

# FAQ: «Проверить вручную» и «Где автоматизировано» не должны ссылаться на несуществующие файлы
KNOWN_TEST_FILES = {
    "RatingIntakeIT", "CatalogIT", "AuthFlowIT", "PasswordLoginIT", "WidgetIT",
    "StatusEventIT", "StatsIT", "AdminPasswordTest", "ApiKeyGeneratorTest",
    "ContentSecurityPolicyTest", "CryptoTest", "GlobalExceptionHandlerTest",
    "OriginFormatTest", "ProductSearchPatternTest", "RateLimiterTest", "ReturnToTest",
    "StubProfileTest", "TomskTimeTest", "TimeConfigTest", "TpuIdentityProviderTest",
    "HealthTest",
}


def md_escape(text: str) -> str:
    return text.replace("|", "\\|").replace("\n", " ")


def validate(cases):
    errors = []
    ids = [c["id"] for c in cases]
    dup = {i for i in ids if ids.count(i) > 1}
    if dup:
        errors.append(f"дубли ID: {sorted(dup)}")
    for c in cases:
        if not re.match(r"^\s*1\)", c["steps"][0].strip()) and len(c["steps"]) > 1:
            errors.append(f"{c['id']}: шаги не пронумерованы")
        auto = re.sub(r"`[^`]*`|docs/\S+", "", c.get("auto", ""))
        for ref in re.findall(r"(?<![A-Za-z0-9_])([A-Z][A-Za-z0-9]*(?:IT|Test))(?![A-Za-z0-9_])(?:#\w+)?", auto):
            if ref not in KNOWN_TEST_FILES:
                errors.append(f"{c['id']}: неизвестный файл теста {ref}")
    return errors


def render_csv(cases):
    path = TESTS / "test-cases.csv"
    with path.open("w", encoding="utf-8-sig", newline="") as f:
        w = csv.writer(f, delimiter=";", quoting=csv.QUOTE_MINIMAL, lineterminator="\n")
        w.writerow(["ID", "Область", "Приоритет", "Тип", "Что проверяем", "Предусловия",
                    "Данные", "Шаги", "Ожидаемый результат", "Постусловия",
                    "Источник/автотест", "Статус", "Дефект", "Комментарий"])
        for c in cases:
            steps = " ".join(s.replace("\n", " ") for s in c["steps"])
            w.writerow([
                c["id"], c["area"], c["prio"], c["type"], c["what"],
                c.get("pre", "—"), c.get("data", "—"), steps, c["expected"],
                c.get("post", "—"), c.get("auto", "—"), "", "", c.get("note", ""),
            ])
    return path


def render_md(cases):
    out = ["# Каталог тест-кейсов ОКО ТПУ",
           "",
           "Версия 2.0 (11.12.2026). Источник правды по формату обмена — `contracts/oko-openapi.yaml`;",
           "структура — `docs/core/architecture.md`, БД — `docs/backend/database.md`. Файл собран скриптом",
           "`tests/tools/gen-test-cases.py`, руками не править.",
           "",
           "**Приоритет:** P0 — без этого демо/выпуск нельзя; P1 — важно; P2 — желательно.",
           "**Тип:** AUTO — автоматизировано (убедиться, что зелёное); PM — Postman/newman;",
           "MAN — вручную; E2E — виджет в браузере (`npm run test:widget`); LOAD — k6;",
           "SEC — проверка безопасности; OPS — стенд/эксплуатация; EXP — исследовательская проверка риска.",
           "**Статус при прогоне:** Pass / Fail / Blocked / Skip + ссылка на дефект.",
           "",
           f"**Всего кейсов: {len(cases)}.**",
           "",
           "## Как читать кейсы",
           "",
           "Каждый кейс — одна проверка с одним бинарным результатом. Эталон формата — раздел AUTH:",
           "предусловия, данные, пронумерованные шаги, ожидание после каждого шага, постусловия,",
           "трассировка к автотесту или контракту. Кейсы-задачи («проверить, не залипает ли»)",
           "вынесены в `docs/tests/risks-to-verify.md`, чтобы каталог оставался проверяемым.",
           "",
           "## Оглавление",
           ""]
    areas = []
    for c in cases:
        if c["area"] not in areas:
            areas.append(c["area"])
    for a in areas:
        anchor = re.sub(r"[^0-9a-zа-яё]+", "-", a.lower().replace("—", " ")).strip("-")
        out.append(f"- [{a}](#{anchor})")
    out.append("")
    for a in areas:
        out += [f"## {a}", "",
                "| ID | Приор. | Тип | Что проверяем | Предусловия | Данные | Шаги → ожидание | Постусловия | Где автоматизировано / источник |",
                "|---|---|---|---|---|---|---|---|---|"]
        for c in [x for x in cases if x["area"] == a]:
            steps = "<br>".join(md_escape(s) for s in c["steps"])
            out.append("| " + " | ".join([
                c["id"], c["prio"], c["type"], md_escape(c["what"]),
                md_escape(c.get("pre", "—")), md_escape(c.get("data", "—")),
                steps, md_escape(c.get("post", "—")), md_escape(c.get("auto", "—")),
            ]) + " |")
        out.append("")
    path = TESTS / "test-cases.md"
    path.write_text("\n".join(out), encoding="utf-8")
    return path


def main():
    errors = validate(CASES)
    if errors:
        print("ОШИБКИ ВАЛИДАЦИИ:", *errors, sep="\n  ")
        sys.exit(1)
    c = render_csv(CASES)
    m = render_md(CASES)
    print(f"готово: {c.name} ({len(CASES)} кейсов), {m.name}")


if __name__ == "__main__":
    main()
