"""Regressão do JAR real com baralho inteiramente fictício."""

from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import subprocess
import tempfile


with tempfile.TemporaryDirectory() as tmp:
    path = Path(tmp, "ficticio.tsv")

    def run(*args):
        return subprocess.run(
            ["java", "-jar", "app.jar", "--deck", str(path), *args],
            text=True, capture_output=True, timeout=20, encoding="utf-8"
        )

    def ok(*args):
        result = run(*args)
        assert result.returncode == 0, result.stderr
        return result.stdout

    day = "2040-01-01"
    card = ("ficticio", "Pergunta inventada", "Resposta inventada", day)
    ok("add", *card)
    assert "revisões=0" in ok("list")
    assert "próxima=2040-01-02" in ok("review", card[0], "5", day, "--if-review-count", "0")
    once = path.read_bytes()
    stale = run("review", card[0], "5", day, "--if-review-count", "0")
    assert stale.returncode == 2 and not stale.stdout
    assert "esperadas: 0" in stale.stderr and "atuais: 1" in stale.stderr
    assert path.read_bytes() == once

    for invalid in ("-1", "1.2", "2147483648", ""):
        result = run("review", card[0], "5", day, "--if-review-count", invalid)
        assert result.returncode == 2 and not result.stdout
        assert path.read_bytes() == once

    # A segunda nota é deliberada e continua válida no mesmo dia.
    assert "próxima=2040-01-07" in ok("review", card[0], "5", day, "--if-review-count", "1")
    assert "revisões=2" in ok("list")
    # A variante anterior continua podendo responder sem confirmação de contagem.
    assert "Revisão registrada" in ok("review", card[0], "0", day)
    assert "revisões=3" in ok("list")

    # Só o cartão fictício do teste: o mesmo ID recriado tem um contador próprio.
    ok("remove", card[0])
    ok("add", *card)
    assert "revisões=0" in ok("list")
    ok("review", card[0], "5", day, "--if-review-count", "0")
    assert "revisões=1" in ok("list")


    # Duas invocações reais com a mesma contagem observada não a aplicam duas vezes.
    with ThreadPoolExecutor(max_workers=2) as pool:
        def attempt(grade):
            return run("review", card[0], grade, day, "--if-review-count", "1")
        attempts = list(pool.map(attempt, ["4", "5"]))
    assert sorted(item.returncode for item in attempts) == [0, 2]
    assert "revisões=2" in ok("list")
