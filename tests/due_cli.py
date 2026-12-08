"""Check the read-only due command with synthetic study cards."""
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
        assert deck.read_bytes() == original
    print("CLI: ordenação, limite, TSV, plano e baralho intacto verificados")


if __name__ == "__main__":
    main()
