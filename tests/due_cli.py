"""Check the read-only due command with synthetic study cards."""
import json
import pathlib
import subprocess
import tempfile


def main():
    with tempfile.TemporaryDirectory() as tmp:
        deck = pathlib.Path(tmp) / "cards.tsv"

        def call(*args):
            return subprocess.run(
                ["java", "-jar", "app.jar", "--deck", str(deck), *args],
                check=True, text=True, capture_output=True, encoding="utf-8",
            ).stdout

        for card, day in [("b", "2026-12-07"), ("a", "2026-12-07"),
                          ("overdue", "2026-12-05"), ("future", "2026-12-08")]:
            call("add", card, "Pergunta local", "Resposta local", day)
        original = deck.read_bytes()
        text = call("due", "2026-12-07", "2")
        assert text.startswith("Revisões pendentes: 3\nExibindo: 2 de 3\n"), text
        assert [row.split(" | ")[0] for row in text.splitlines()[2:]] == ["overdue", "a"], text
        header = "cartao\tproxima_revisao\n"
        assert call("due", "2026-12-07", "2", "--tsv") == (
            header + "overdue\t2026-12-05\na\t2026-12-07\n"
        )
        assert call("due", "2026-12-07", "--tsv") == (
            header + "overdue\t2026-12-05\na\t2026-12-07\nb\t2026-12-07\n"
        )
        assert call("due", "2026-12-04", "--tsv") == header
        assert call("due", "2026-12-07", "--overdue-only", "--tsv") == (
            header + "overdue\t2026-12-05\n"
        )
        assert call("due", "2026-12-05", "--tsv", "--overdue-only") == header
        for flags in [("--overdue-only", "--overdue-only"), ("--overdue-only", "--alien")]:
            invalid = subprocess.run(
                ["java", "-jar", "app.jar", "--deck", str(deck), "due", "2026-12-07", *flags],
                text=True, capture_output=True, encoding="utf-8",
            )
            assert invalid.returncode == 2 and not invalid.stdout, invalid
        today = call("due", "2026-12-07", "1", "--today-only")
        assert today.splitlines()[:2] == ["Revisões do dia: 2", "Exibindo: 1 de 2"], today
        assert today.splitlines()[2].startswith("a | "), today
        assert call("due", "2026-12-07", "--tsv", "--today-only") == (
            header + "a\t2026-12-07\nb\t2026-12-07\n"
        )
        assert call("due", "2026-12-06", "--today-only", "--tsv") == header
        assert call("due", "2026-12-07", "--count-only") == "3\n"
        assert call("due", "2026-12-07", "--today-only", "--count-only") == "2\n"
        assert call("due", "2026-12-07", "--count-only", "--overdue-only") == "1\n"
        assert call("due", "2026-12-04", "--count-only") == "0\n"
        for args in [
            ("2026-12-07", "1", "--count-only"),
            ("2026-12-07", "--tsv", "--count-only"),
            ("2026-12-07", "--count-only", "--count-only"),
            ("2026-12-07", "--today-only", "--overdue-only", "--count-only"),
            ("2026-02-30", "--count-only"),
        ]:
            invalid = subprocess.run(
                ["java", "-jar", "app.jar", "--deck", str(deck), "due", *args],
                text=True, capture_output=True, encoding="utf-8",
            )
            assert invalid.returncode == 2 and not invalid.stdout and invalid.stderr, invalid
        assert deck.read_bytes() == original
        deck.write_text("nao e um baralho", encoding="utf-8")
        invalid_deck = subprocess.run(
            ["java", "-jar", "app.jar", "--deck", str(deck), "due", "2026-12-07", "--count-only"],
            text=True, capture_output=True, encoding="utf-8",
        )
        assert invalid_deck.returncode == 2 and not invalid_deck.stdout and invalid_deck.stderr, invalid_deck
        assert deck.read_text(encoding="utf-8") == "nao e um baralho"
        deck.write_bytes(original)
        for flags in [("--today-only", "--overdue-only"), ("--today-only", "--today-only")]:
            invalid = subprocess.run(
                ["java", "-jar", "app.jar", "--deck", str(deck), "due", "2026-12-07", *flags],
                text=True, capture_output=True, encoding="utf-8",
            )
            assert invalid.returncode == 2 and not invalid.stdout, invalid
        plan = call("plan", "2026-12-07", "2")
        assert plan.splitlines() == [
            "Plano de revisão: 2 dia(s)",
            "Já atrasados no primeiro dia: 1",
            "2026-12-07 | revisões=3",
            "2026-12-08 | revisões=1",
        ], plan
        assert call("plan", "2026-12-05", "1").splitlines() == [
            "Plano de revisão: 1 dia(s)",
            "2026-12-05 | revisões=1",
        ]
        compact = json.loads(call("plan", "2026-12-07", "3", "--summary-only"))
        assert compact == {"dias": 3, "dias_com_revisoes": 2, "revisoes": 4, "atrasadas": 1}, compact
        empty_summary = json.loads(call("plan", "2026-12-04", "1", "--summary-only"))
        assert empty_summary == {"dias": 1, "dias_com_revisoes": 0, "revisoes": 0, "atrasadas": 0}
        for other in ("--tsv", "--skip-empty", "--summary-only"):
            invalid_summary = subprocess.run(
                ["java", "-jar", "app.jar", "--deck", str(deck),
                 "plan", "2026-12-07", "--summary-only", other],
                text=True, capture_output=True, encoding="utf-8",
            )
            assert invalid_summary.returncode == 2 and not invalid_summary.stdout
        plan_header = "data\trevisoes\tatrasadas"
        assert call("plan", "2026-12-07", "3", "--tsv").splitlines() == [
            plan_header,
            "2026-12-07\t3\t1",
            "2026-12-08\t1\t0",
            "2026-12-09\t0\t0",
        ]
        assert call("plan", "2026-12-07", "3", "--tsv", "--skip-empty").splitlines() == [
            plan_header, "2026-12-07\t3\t1", "2026-12-08\t1\t0",
        ]
        assert call("plan", "2026-12-04", "2", "--skip-empty").splitlines() == [
            "Plano de revisão: 2 dia(s)", "2026-12-05 | revisões=1",
        ]
        assert call("plan", "+999999999-12-30", "2", "--tsv").splitlines() == [
            plan_header, "+999999999-12-30\t4\t4", "+999999999-12-31\t0\t0",
        ]
        for flags in [(), ("--tsv",), ("--summary-only",)]:
            beyond = subprocess.run(
                ["java", "-jar", "app.jar", "--deck", str(deck),
                 "plan", "+999999999-12-30", "3", *flags],
                text=True, capture_output=True, encoding="utf-8",
            )
            assert beyond.returncode == 2 and not beyond.stdout, beyond
            assert "A janela ultrapassa a última data suportada (+999999999-12-31)" in beyond.stderr, beyond
        assert deck.read_bytes() == original
        empty_deck = pathlib.Path(tmp) / "ausente.tsv"
        empty = subprocess.run(
            ["java", "-jar", "app.jar", "--deck", str(empty_deck),
             "plan", "2026-12-04", "2", "--skip-empty", "--tsv"],
            check=True, text=True, capture_output=True, encoding="utf-8",
        )
        assert empty.stdout.splitlines() == [plan_header] and not empty_deck.exists()
        repeated = subprocess.run(
            ["java", "-jar", "app.jar", "--deck", str(deck),
             "plan", "2026-12-07", "--skip-empty", "--skip-empty"],
            text=True, capture_output=True, encoding="utf-8",
        )
        assert repeated.returncode == 2 and not repeated.stdout
        default = call("plan", "2026-12-05", "--tsv").splitlines()
        assert len(default) == 8 and default[1] == "2026-12-05\t1\t0", default
        rejected = subprocess.run(
            ["java", "-jar", "app.jar", "--deck", str(deck), "plan", "2026-12-07", "32", "--tsv"],
            text=True, capture_output=True, encoding="utf-8",
        )
        assert rejected.returncode == 2 and not rejected.stdout, rejected
        assert deck.read_bytes() == original
        call("add", "multilinha", "Primeira\r\nSegunda\rTerceira\nQuarta", "Resposta local", "2026-12-04")
        original = deck.read_bytes()
        summary = "multilinha | Primeira Segunda Terceira Quarta | próxima=2026-12-04 | sequência=0 | revisões=0"
        assert call("due", "2026-12-04").splitlines() == ["Revisões pendentes: 1", summary]
        assert summary in call("list").splitlines()
        assert call("search", "Terceira").splitlines() == ["Encontrados: 1", summary]
        assert call("show", "multilinha").splitlines()[2:6] == ["Primeira", "Segunda", "Terceira", "Quarta"]
        assert deck.read_bytes() == original
        call("add", "oldest", "Pergunta local", "Resposta local", "2026-12-03")
        original = deck.read_bytes()
        text = call("due", "2026-12-07", "1", "--overdue-only")
        assert text.startswith("Revisões atrasadas: 3\nExibindo: 1 de 3\n"), text
        assert text.splitlines()[2].startswith("oldest | "), text
        assert deck.read_bytes() == original
    print("CLI: ordenação, limite, TSV, plano, cartões multilinha e baralho intacto verificados")


if __name__ == "__main__":
    main()
