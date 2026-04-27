import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.JsonValue;
import com.openai.models.FunctionDefinition;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.chat.completions.ChatCompletionMessage;
import com.openai.models.chat.completions.ChatCompletionMessageParam;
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

        // 1. Build User Message Param explicitly
        List<ChatCompletionMessageParam> messages = new ArrayList<>();
        messages.add(ChatCompletionMessageParam.ofUser(
            com.openai.models.chat.completions.ChatCompletionUserMessageParam.builder()
                .role(com.openai.models.chat.completions.ChatCompletionUserMessageParam.Role.USER)
                .content(com.openai.models.chat.completions.ChatCompletionUserMessageParam.Content.ofText(prompt))
                .build()
        ));

        // Tool Definition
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

        while (true) {
            ChatCompletion response = client.chat().completions().create(
                    ChatCompletionCreateParams.builder()
                            .model("anthropic/claude-haiku-4.5")
                            .messages(messages) 
                            .addTool(readTool)
                            .build()
            );

            if (response.choices().isEmpty()) break;

            ChatCompletionMessage assistantMsg = response.choices().get(0).message();
            
            // 2. Add Assistant Message to history manually
            messages.add(ChatCompletionMessageParam.ofAssistant(
                com.openai.models.chat.completions.ChatCompletionAssistantMessageParam.builder()
                    .role(com.openai.models.chat.completions.ChatCompletionAssistantMessageParam.Role.ASSISTANT)
                    .content(assistantMsg.content().orElse(null))
                    .toolCalls(assistantMsg.toolCalls().orElse(null))
                    .build()
            ));

            if (assistantMsg.toolCalls().isPresent() && !assistantMsg.toolCalls().get().isEmpty()) {
                for (ChatCompletionMessageToolCall toolCall : assistantMsg.toolCalls().get()) {
                    if ("Read".equals(toolCall.function().name())) {
                        String filePath = parseFilePath(toolCall.function().arguments());
                        String content;
                        try {
                            content = Files.readString(Paths.get(filePath));
                        } catch (Exception e) {
                            content = "Error: " + e.getMessage();
                        }

                        // 3. Add Tool Result Message explicitly
                        messages.add(ChatCompletionMessageParam.ofTool(
                            com.openai.models.chat.completions.ChatCompletionToolMessageParam.builder()
                                .role(com.openai.models.chat.completions.ChatCompletionToolMessageParam.Role.TOOL)
                                .toolCallId(toolCall.id())
                                .content(com.openai.models.chat.completions.ChatCompletionToolMessageParam.Content.ofText(content))
                                .build()
                        ));
                    }
                }
            } else {
                System.out.print(assistantMsg.content().orElse(""));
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