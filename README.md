# FRIDAY-AI

A small command-line personal AI assistant powered by Anthropic's Claude API.

## Requirements

- Python 3.10 or newer
- An Anthropic API key

## Setup

```bash
python -m venv .venv
source .venv/bin/activate  # Windows: .venv\\Scripts\\activate
python -m pip install -r requirements.txt
```

Set your API key in the environment. Do not commit the key to the repository.

```bash
export ANTHROPIC_API_KEY="your-api-key"  # Windows PowerShell: $env:ANTHROPIC_API_KEY="your-api-key"
```

Optionally choose a model supported by your Anthropic account with `ANTHROPIC_MODEL`; the default is `claude-3-5-haiku-latest`.

## Run

```bash
python friday.py
```

FRIDAY keeps the most recent 20 messages in memory for conversational context. Type `exit` or `quit` to end the session. Conversation history is not saved between runs.
