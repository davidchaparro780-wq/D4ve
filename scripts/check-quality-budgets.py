#!/usr/bin/env python3
"""Comprueba que las líneas base de calidad no crezcan por encima del presupuesto.

Uso:
    python3 scripts/check-quality-budgets.py [--show]

Lee scripts/quality-budgets.json y compara los recuentos actuales de
app/lint-baseline.xml, app/ktlint-baseline.xml y app/detekt-baseline.xml.
También verifica que no reaparezcan identificadores de Lint corregidos.
"""
from __future__ import annotations

import argparse
import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BUDGET_FILE = ROOT / "scripts/quality-budgets.json"

LINT_BASELINE = ROOT / "app/lint-baseline.xml"
KTLINT_BASELINE = ROOT / "app/ktlint-baseline.xml"
DETEKT_BASELINE = ROOT / "app/detekt-baseline.xml"


def load_lint(path: Path) -> tuple[int, list[str]]:
    root = ET.parse(path).getroot()
    issues = root.findall("issue")
    return len(issues), [issue.get("id", "") for issue in issues]


def load_ktlint(path: Path) -> tuple[int, int]:
    root = ET.parse(path).getroot()
    files = root.findall("file")
    errors = sum(len(file.findall("error")) for file in files)
    return len(files), errors


def load_detekt(path: Path) -> int:
    root = ET.parse(path).getroot()
    return len(root.findall("./CurrentIssues/ID"))


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--show", action="store_true", help="Muestra los recuentos actuales")
    args = parser.parse_args()

    budgets = json.loads(BUDGET_FILE.read_text(encoding="utf-8"))
    lint_count, lint_ids = load_lint(LINT_BASELINE)
    ktlint_files, ktlint_errors = load_ktlint(KTLINT_BASELINE)
    detekt_count = load_detekt(DETEKT_BASELINE)

    failures: list[str] = []

    lint_budget = int(budgets["lint"]["maxIssues"])
    ktlint_budget = budgets["ktlint"]
    detekt_budget = int(budgets["detekt"]["maxIssues"])

    if lint_count > lint_budget:
        failures.append(f"Lint: {lint_count} incidencias > presupuesto {lint_budget}")
    if ktlint_files > int(ktlint_budget["maxFiles"]):
        failures.append(
            f"ktlint: {ktlint_files} archivos > presupuesto {ktlint_budget['maxFiles']}"
        )
    if ktlint_errors > int(ktlint_budget["maxIssues"]):
        failures.append(
            f"ktlint: {ktlint_errors} incidencias > presupuesto {ktlint_budget['maxIssues']}"
        )
    if detekt_count > detekt_budget:
        failures.append(f"detekt: {detekt_count} incidencias > presupuesto {detekt_budget}")

    lint_id_set = set(lint_ids)
    for forbidden in budgets.get("forbiddenLintIds", []):
        if forbidden in lint_id_set:
            failures.append(f"Lint: reaparece el identificador corregido '{forbidden}'")

    print(f"Lint:   {lint_count} / {lint_budget} incidencias")
    print(
        f"ktlint: {ktlint_files} / {ktlint_budget['maxFiles']} archivos, "
        f"{ktlint_errors} / {ktlint_budget['maxIssues']} incidencias"
    )
    print(f"detekt: {detekt_count} / {detekt_budget} incidencias")

    if lint_count < lint_budget:
        print(f"Aviso: el presupuesto de Lint se puede reducir a {lint_count}.")
    if detekt_count < detekt_budget:
        print(f"Aviso: el presupuesto de detekt se puede reducir a {detekt_count}.")

    if failures:
        print("\nPresupuesto de calidad incumplido:", file=sys.stderr)
        for failure in failures:
            print(f"  - {failure}", file=sys.stderr)
        return 1

    if args.show:
        print("Dentro del presupuesto de calidad.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
