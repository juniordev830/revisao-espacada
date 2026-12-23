"""Exercise search through the packaged JAR, using only synthetic cards."""
from pathlib import Path
import subprocess
import tempfile


def main():
    with tempfile.TemporaryDirectory() as tmp:
        deck = Path(tmp) / "cards.tsv"

        def call(*args):
            return subprocess.run(
                ["java", "-jar", "app.jar", "--deck", str(deck), *args],
                check=True, text=True, capture_output=True, encoding="utf-8", timeout=10,
            ).stdout

        for card, question, answer, day in (
            ("pergunta", "O que significa oração?", "Descrição fictícia", "2026-12-07"),
            ("resposta", "Qual termo foi estudado?", "Oração no contexto", "2026-12-05"),
            ("CafeID", "Outra entrada", "Outra resposta", "2026-12-08"),
            ("grego", "Palavra fictícia: έ", "Outro alfabeto", "2026-12-08"),
        ):
            call("add", card, question, answer, day)

        original = deck.read_bytes()
        texto = call("search", " ORACAO ")
        assert texto.splitlines()[0] == "Encontrados: 2", texto
        assert [linha.split(" | ")[0] for linha in texto.splitlines()[1:]] == ["resposta", "pergunta"]
        assert "O que significa oração?" in texto and "Oração no contexto" not in texto
        assert call("search", "orac\u0327a\u0303o") == texto
        assert "CafeID |" in call("search", "CAFEID")
        assert call("search", "caféid") == "Encontrados: 0\n"
        assert call("search", "ε") == "Encontrados: 0\n"
        assert "grego |" in call("search", "έ")
        assert call("search", "").startswith("Encontrados: 4\n")
        assert call("search", "ORACAO", "--count-only") == "2\n"
        assert call("search", "inexistente", "--count-only") == "0\n"
        assert call("search", "", "--count-only") == "4\n"
        for flags in [("--bogus",), ("--count-only", "--count-only")]:
            invalid = subprocess.run(
                ["java", "-jar", "app.jar", "--deck", str(deck), "search", "ORACAO", *flags],
                text=True, capture_output=True, timeout=10,
            )
            assert invalid.returncode == 2 and not invalid.stdout
        assert deck.read_bytes() == original

        # Real malformed persisted card: reports field and line only, never the data.
        rows = original.decode().splitlines()
        for column, field in ((3, "intervalo"), (4, "sequência"), (5, "facilidade"),
                              (6, "próxima revisão"), (7, "contagem"), (8, "última revisão")):
            fields = rows[1].split("\t")
            fields[column] = "DADO_RESERVADO_TESTE"
            broken = ("\n".join([rows[0], "\t".join(fields), *rows[2:]]) + "\n").encode()
            deck.write_bytes(broken)
            result = subprocess.run(
                ["java", "-jar", "app.jar", "--deck", str(deck), "search", "", "--count-only"],
                capture_output=True, text=True, encoding="utf-8", timeout=10,
            )
            assert result.returncode == 2 and not result.stdout
            assert "DADO_RESERVADO_TESTE" not in result.stderr, result.stderr
            assert "Linha 2" in result.stderr and field in result.stderr, result.stderr
            assert deck.read_bytes() == broken
        for column, field in ((1, "pergunta"), (2, "resposta")):
            for malformed in ("DADO%PRIVADO", "_w"):
                fields = rows[1].split("\t")
                fields[column] = malformed
                broken = ("\n".join([rows[0], "\t".join(fields), *rows[2:]]) + "\n").encode()
                deck.write_bytes(broken)
                for args in (("search", "", "--count-only"), ("remove", "pergunta")):
                    result = subprocess.run(
                        ["java", "-jar", "app.jar", "--deck", str(deck), *args],
                        capture_output=True, text=True, encoding="utf-8", timeout=10,
                    )
                    assert result.returncode == 2 and not result.stdout
                    assert "Linha 2" in result.stderr and field in result.stderr, result.stderr
                    assert malformed not in result.stderr
                    assert deck.read_bytes() == broken
        deck.write_bytes(original)
    print("CLI: busca, acentos latinos e baralho intacto verificados")


if __name__ == "__main__":
    main()
