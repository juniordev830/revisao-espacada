"""Verify the packaged CLI with separate JVM processes and synthetic cards."""
from pathlib import Path
from subprocess import Popen, PIPE, run
from tempfile import TemporaryDirectory


def command(deck, *args):
    return ["java", "-jar", "app.jar", "--deck", str(deck), *args]


def concurrent_add(deck, ids):
    processes = [
        Popen(command(deck, "add", card, "Pergunta", "Resposta", "2026-01-01"),
              stdout=PIPE, stderr=PIPE, text=True)
        for card in ids
    ]
    try:
        results = []
        for process in processes:
            stdout, stderr = process.communicate(timeout=30)
            results.append((process.returncode, stdout, stderr))
        return results
    finally:
        for process in processes:
            if process.poll() is None:
                process.kill()
                process.communicate()


with TemporaryDirectory() as directory:
    deck = Path(directory) / "deck.tsv"
    lock = deck.with_name(deck.name + ".gx-deck.lock")
    assert "Total de cartões: 0" in run(command(deck, "list"), check=True, capture_output=True, text=True).stdout
    assert not deck.exists() and not lock.exists()

    ids = [f"cartao-{index:02}" for index in range(8)]
    results = concurrent_add(deck, ids)
    assert all(code == 0 for code, _, _ in results), results
    out = run(command(deck, "list"), check=True, capture_output=True, text=True).stdout
    assert "Total de cartões: 8" in out and all(f"{card} |" in out for card in ids), out
    assert lock.is_file()

    results = concurrent_add(deck, ["repetido", "repetido"])
    assert sorted(code for code, _, _ in results) == [0, 2], results
    out = run(command(deck, "list"), check=True, capture_output=True, text=True).stdout
    assert "Total de cartões: 9" in out and out.count("repetido |") == 1, out

    before = deck.read_bytes()
    invalid = run(command(deck, "edit", "inexistente", "Pergunta", "Resposta"), capture_output=True)
    assert invalid.returncode == 2 and deck.read_bytes() == before, invalid
    run(command(deck, "review", "repetido", "5", "2026-01-01"), check=True)
    assert deck.read_bytes() != before

print("4 cenários concorrentes e de persistência da CLI OK")
