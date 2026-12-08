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
        assert deck.read_bytes() == original
    print("CLI: busca, acentos latinos e baralho intacto verificados")


if __name__ == "__main__":
    main()
