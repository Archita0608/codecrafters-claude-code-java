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

        // 1. Define the tool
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

        // 2. Request completion
        ChatCompletion response = client.chat().completions().create(
                ChatCompletionCreateParams.builder()
                        .model("anthropic/claude-haiku-4.5")
                        .addUserMessage(prompt)
                        .addTool(readTool)
                        .build()
        );

        if (response.choices().isEmpty()) {
            throw new RuntimeException("no choices in response");
        }

        ChatCompletionMessage message = response.choices().get(0).message();

        // 3. Handle Tool Calls
        if (message.toolCalls().isPresent() && !message.toolCalls().get().isEmpty()) {
            ChatCompletionMessageToolCall toolCall = message.toolCalls().get().get(0);
            String functionName = toolCall.function().name();
            
            if ("Read".equals(functionName)) {
                String arguments = toolCall.function().arguments();
                // Simple parsing for {"file_path": "..."}
                String filePath = parseFilePath(arguments);
                
                try {
                    String content = Files.readString(Paths.get(filePath));
                    System.out.print(content);
                } catch (Exception e) {
                    System.err.println("Error reading file: " + e.getMessage());
                }
            }
        } else {
            // 4. Handle regular text response
            System.out.print(message.content().orElse(""));
        }
    }

    /**
     * Helper to extract file_path from JSON string like {"file_path": "apple.py"}
     */
    private static String parseFilePath(String json) {
        // Find the value after "file_path":
        int start = json.indexOf("\"file_path\":") + 12;
        int firstQuote = json.indexOf("\"", start) + 1;
        int lastQuote = json.indexOf("\"", firstQuote);
        return json.substring(firstQuote, lastQuote);
    }
}