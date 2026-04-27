import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.JsonValue;
import com.openai.models.FunctionDefinition;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.chat.completions.ChatCompletionMessage;
import com.openai.models.chat.completions.ChatCompletionTool;
import com.openai.models.chat.completions.ChatCompletionMessageToolCall;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;

public class Main {
    public static void main(String[] args) {
        if (args.length < 2 || !"-p".equals(args[0])) {
            System.err.println("Usage: program -p <prompt>");
            System.exit(1);
        }

        String prompt = args[1];
        String apiKey = System.getenv("OPENROUTER_API_KEY");
        String baseUrl = System.getenv("OPENROUTER_BASE_URL") != null 
            ? System.getenv("OPENROUTER_BASE_URL") 
            : "https://openrouter.ai/api/v1";

        if (apiKey == null || apiKey.isEmpty()) {
            throw new RuntimeException("OPENROUTER_API_KEY is not set");
        }

        OpenAIClient client = OpenAIOkHttpClient.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .build();

        // 1. Initialize message history
        List<ChatCompletionMessage> messages = new ArrayList<>();
        messages.add(ChatCompletionMessage.builder()
                .role(ChatCompletionMessage.Role.USER)
                .content(prompt)
                .build());

        // Define the tool
        Map<String, Object> parametersMap = Map.of(
            "type", "object",
            "properties", Map.of(
                "file_path", Map.of(
                    "type", "string",
                    "description", "The path to the file to read"
                )
            ),
            "required", List.of("file_path")
        );

        ChatCompletionTool readTool = ChatCompletionTool.builder()
                .type(JsonValue.from("function"))
                .function(FunctionDefinition.builder()
                        .name("Read")
                        .description("Read and return the contents of a file")
                        .parameters(JsonValue.from(parametersMap))
                        .build())
                .build();

        // 2. Start the Agent Loop
        while (true) {
            ChatCompletion response = client.chat().completions().create(
                    ChatCompletionCreateParams.builder()
                            .model("anthropic/claude-haiku-4.5")
                            .messages(messages) // Send the entire history
                            .addTool(readTool)
                            .build()
            );

            if (response.choices().isEmpty()) break;

            ChatCompletionMessage assistantMessage = response.choices().get(0).message();
            messages.add(assistantMessage); // Record assistant's response in history

            // 3. Check for tool calls
            if (assistantMessage.toolCalls().isPresent() && !assistantMessage.toolCalls().get().isEmpty()) {
                for (ChatCompletionMessageToolCall toolCall : assistantMessage.toolCalls().get()) {
                    String functionName = toolCall.function().name();
                    
                    if ("Read".equals(functionName)) {
                        String filePath = parseFilePath(toolCall.function().arguments());
                        String content;
                        try {
                            content = Files.readString(Paths.get(filePath));
                        } catch (Exception e) {
                            content = "Error reading file: " + e.getMessage();
                        }

                        // 4. Feed the tool result back into the history
                        messages.add(ChatCompletionMessage.builder()
                                .role(ChatCompletionMessage.Role.TOOL)
                                .toolCallId(toolCall.id())
                                .content(content)
                                .build());
                    }
                }
                // Continue loop to send tool results back to the LLM
            } else {
                // 5. Final response received (no more tool calls)
                System.out.print(assistantMessage.content().orElse(""));
                break;
            }
        }
    }

    private static String parseFilePath(String json) {
        int start = json.indexOf("\"file_path\":") + 12;
        int firstQuote = json.indexOf("\"", start) + 1;
        int lastQuote = json.indexOf("\"", firstQuote);
        return json.substring(firstQuote, lastQuote);
    }
}