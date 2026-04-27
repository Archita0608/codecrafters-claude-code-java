[![progress-banner](https://backend.codecrafters.io/progress/claude-code/97fbdd6a-e734-4ce8-bbe3-281117ea9393)](https://app.codecrafters.io/users/codecrafters-bot?r=2qF)

This is a starting point for Java solutions to the
["Build Your own Claude Code" Challenge](https://codecrafters.io/challenges/claude-code).

Claude Code Clone (Java)
This is a local development agent built in Java that uses the OpenAI SDK (via OpenRouter) to interact with your file system and execute terminal commands. It functions as a loop-based agent capable of autonomous file manipulation and system exploration based on user prompts.

🚀 Features
Autonomous Agent Loop: Maintains a conversation history and iterates until the user's request is fully resolved.

Tool-Use Capabilities:

Read: Inspects the contents of local files.

Write: Creates or updates files with specified content.

Bash: Executes shell commands and captures output (STDOUT/STDERR) to inform its next steps.

Intelligent Context: Automatically feeds tool results back to the LLM to allow for multi-step reasoning.

🛠 Prerequisites
Java 17+

Maven (for dependency management and compilation)

An API Key from OpenRouter (or any OpenAI-compatible provider).

⚙️ Configuration
Set the following environment variables before running the program:

Bash
export OPENROUTER_API_KEY="your_api_key_here"
# Optional: Defaults to OpenRouter's v1 endpoint
export OPENROUTER_BASE_URL="https://openrouter.ai/api/v1" 
📖 Usage
Compile and run the agent using the provided shell script:

Bash
./your_program.sh -p "Your instruction here"
Examples:
Code Generation: ./your_program.sh -p "Create a simple Python script in app/main.py that prints 'Hello World'"

Project Analysis: ./your_program.sh -p "List the files in this directory and tell me what the README says about setup."

System Tasks: ./your_program.sh -p "Run the tests using the command 'mvn test' and fix any files that fail."

🏗 How it Works
Parsing: The CLI accepts a prompt via the -p flag.

Reasoning: The prompt is sent to anthropic/claude-haiku-4.5.

Action: If the model needs information or needs to make a change, it calls a tool (Read, Write, or Bash).

Execution: The Java backend executes the requested tool locally.

Observation: The results are appended to the message history and sent back to the model.

Completion: The loop ends when the model provides a final text response to the user.
