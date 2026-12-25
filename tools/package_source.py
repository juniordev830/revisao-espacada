"""Create a deterministic, private source-only ZIP."""
from argparse import ArgumentParser
from pathlib import Path
from zipfile import ZIP_STORED, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
FILES = (
    "ARQUITETURA.md", "CHANGELOG.md", "Deck.kt", "DeckCli.kt",
    "DeckTests.kt", "Main.kt", "README.md", "VERSION",
    "docs/ENGENHARIA_REVERSA.md", "docs/GUIA_DE_VALIDACAO.md",
    "docs/SPEC-ATRASOS-NO-PLANO.md", "docs/SPEC-BUSCA-ACENTOS.md",
    "docs/SPEC-CONFIRMAR-CONTAGEM.md", "docs/SPEC-ESCRITAS-CONCORRENTES.md",
    "tests/concurrent_cli.py", "tests/control_cli.py", "tests/due_cli.py",
    "tests/review_guard_cli.py", "tests/search_cli.py", "tools/package_source.py",
    "tools/verify_source.sh",
)

def build(output: Path) -> None:
    assets = []
    for name in sorted(FILES):
        path = ROOT / name
        if not path.is_file() or path.resolve() != path:
            raise ValueError(f"expected regular source file: {name}")
        assets.append((name, path.read_bytes()))
    output.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(output, "x", compression=ZIP_STORED) as archive:
        for name, data in assets:
            info = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            archive.writestr(info, data)

if __name__ == "__main__":
    version = (ROOT / "VERSION").read_text().strip()
    if version != "0.1.0":
        raise ValueError("unsupported source bundle version")
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path,
                        default=ROOT / "dist" / f"revisao-espacada-{version}-source.zip")
    args = parser.parse_args()
    build(args.output)
    print(args.output)
