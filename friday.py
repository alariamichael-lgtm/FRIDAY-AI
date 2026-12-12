from __future__ import annotations

import os
import sys

import anthropic

MODEL = os.getenv("ANTHROPIC_MODEL", "claude-3-5-haiku-latest")
MAX_HISTORY_MESSAGES = 20
SYSTEM_PROMPT = (
    "You are FRIDAY, a helpful personal AI assistant. Be clear, thoughtful, "
    "and honest about uncertainty."
)


def main() -> int:
    if not os.getenv("ANTHROPIC_API_KEY"):
        print(
            "Missing ANTHROPIC_API_KEY. Set it in your environment before starting FRIDAY.",
            file=sys.stderr,
        )
        return 1

    client = anthropic.Anthropic()
    messages: list[dict[str, str]] = []

    print("FRIDAY is ready. Type 'exit' or 'quit' to leave.")
    while True:
        try:
            prompt = input("\nYou: ").strip()
        except EOFError:
            print()
            break

        if prompt.lower() in {"exit", "quit"}:
            break
        if not prompt:
            continue

        messages.append({"role": "user", "content": prompt})
        try:
            response = client.messages.create(
                model=MODEL,
                max_tokens=1024,
                system=SYSTEM_PROMPT,
                messages=messages,
            )
        except anthropic.APIError as error:
            messages.pop()
            print(f"\nFRIDAY couldn't reach the model: {error}", file=sys.stderr)
            continue

        answer = "\n".join(
            block.text for block in response.content if block.type == "text"
        ).strip()
        if not answer:
            messages.pop()
            print("\nFRIDAY received no text response. Please try again.", file=sys.stderr)
            continue

        print(f"\nFRIDAY: {answer}")
        messages.append({"role": "assistant", "content": answer})
        if len(messages) > MAX_HISTORY_MESSAGES:
            messages = messages[-MAX_HISTORY_MESSAGES:]

    print("Goodbye!")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
