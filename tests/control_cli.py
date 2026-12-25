"""Regression: prevent terminal control sequences in persisted text and errors."""
import base64
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

with TemporaryDirectory() as directory:
    deck = Path(directory) / "deck.tsv"
    def call(*args):
        return run(["java", "-jar", "app.jar", "--deck", str(deck), *args],
                   capture_output=True, timeout=10)
    assert call("add", "sample", "Pergunta", "Resposta", "2026-12-25").returncode == 0
    original = deck.read_bytes()
    for control in ("\x85", "\x9b", "\x9d"):
        for text in ((f"Pergunta{control}X", "Resposta"), ("Pergunta", f"Resposta{control}")):
            result = call("edit", "sample", *text)
            assert result.returncode == 2 and not result.stdout, result
            assert deck.read_bytes() == original
        fields = original.decode().splitlines()[1].split("\t")
        fields[1] = base64.urlsafe_b64encode(f"Fictícia{control}31m".encode()).decode().rstrip("=")
        damaged = (original.decode().splitlines()[0] + "\n" + "\t".join(fields) + "\n").encode()
        deck.write_bytes(damaged)
        result = call("show", "sample")
        assert result.returncode == 2 and not result.stdout, result
        assert deck.read_bytes() == damaged
        deck.write_bytes(original)
    for args in (("show", "missing\x1b[31m"), ("bad\x9b31m",), ("show", "line\nnew")):
        result = call(*args)
        assert result.returncode == 2 and not result.stdout, result
        assert b"\x1b" not in result.stderr and b"\xc2\x9b" not in result.stderr
        assert result.stderr.count(b"\n") == 1 and b"\\u" in result.stderr
        assert deck.read_bytes() == original
    # Multiline cards and ordinary UTF-8 remain supported.
    assert call("edit", "sample", "Pergunta\ncom\tacentuação", "Resposta 😀").returncode == 0
    assert b"Resposta " in call("show", "sample").stdout
print("Controles ISO no texto e diagnóstico verificados.")
