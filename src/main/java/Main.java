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
import com.openai.models.chat.completions.ChatCompletionUserMessageParam;
import com.openai.models.chat.completions.ChatCompletionAssistantMessageParam;
import com.openai.models.chat.completions.ChatCompletionToolMessageParam;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;
import java.util.stream.Collectors;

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

        List<ChatCompletionMessageParam> messages = new ArrayList<>();
        messages.add(ChatCompletionMessageParam.ofUser(
            ChatCompletionUserMessageParam.builder()
                .content(ChatCompletionUserMessageParam.Content.ofText(prompt))
                .build()
        ));

        // Define Tools
        ChatCompletionTool readTool = createTool("Read", "Read and return the contents of a file", 
            Map.of("file_path", Map.of("type", "string", "description", "The path to the file to read")), 
            List.of("file_path"));

        ChatCompletionTool writeTool = createTool("Write", "Write content to a file", 
            Map.of(
                "file_path", Map.of("type", "string", "description", "The path of the file to write to"),
                "content", Map.of("type", "string", "description", "The content to write to the file")
            ), 
            List.of("file_path", "content"));

        // 1. Define the Bash Tool
        ChatCompletionTool bashTool = createTool("Bash", "Execute a shell command", 
            Map.of("command", Map.of("type", "string", "description", "The command to execute")), 
            List.of("command"));

        while (true) {
            ChatCompletion response = client.chat().completions().create(
                    ChatCompletionCreateParams.builder()
                            .model("anthropic/claude-haiku-4.5")
                            .messages(messages) 
                            .tools(List.of(readTool, writeTool, bashTool)) 
                            .build()
            );

            if (response.choices().isEmpty()) break;

            ChatCompletionMessage assistantMsg = response.choices().get(0).message();
            ChatCompletionAssistantMessageParam.Builder assistantBuilder = ChatCompletionAssistantMessageParam.builder()
                    .content(assistantMsg.content().orElse(""));

            if (assistantMsg.toolCalls().isPresent()) {
                assistantBuilder.toolCalls(assistantMsg.toolCalls().get());
            }

            messages.add(ChatCompletionMessageParam.ofAssistant(assistantBuilder.build()));

            if (assistantMsg.toolCalls().isPresent() && !assistantMsg.toolCalls().get().isEmpty()) {
                for (ChatCompletionMessageToolCall toolCall : assistantMsg.toolCalls().get()) {
                    String funcName = toolCall.function().name();
                    String argsJson = toolCall.function().arguments();
                    String toolResult;

                    try {
                        if ("Read".equals(funcName)) {
                            toolResult = Files.readString(Paths.get(parseJsonArg(argsJson, "file_path")));
                        } else if ("Write".equals(funcName)) {
                            Files.writeString(Paths.get(parseJsonArg(argsJson, "file_path")), parseJsonArg(argsJson, "content"));
                            toolResult = "Success";
                        } else if ("Bash".equals(funcName)) {
                            // 2. Execute the shell command
                            String command = parseJsonArg(argsJson, "command");
                            Process process = new ProcessBuilder("bash", "-c", command).start();
                            
                            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                                toolResult = reader.lines().collect(Collectors.joining("\n"));
                            }
                            process.waitFor();
                        } else {
                            toolResult = "Error: Unknown tool";
                        }
                    } catch (Exception e) {
                        toolResult = "Error: " + e.getMessage();
                    }

                    messages.add(ChatCompletionMessageParam.ofTool(
                        ChatCompletionToolMessageParam.builder()
                            .toolCallId(toolCall.id())
                            .content(ChatCompletionToolMessageParam.Content.ofText(toolResult))
                            .build()
                    ));
                }
            } else {
                System.out.print(assistantMsg.content().orElse(""));
                break;
            }
        }
    }

    private static ChatCompletionTool createTool(String name, String desc, Map<String, Object> props, List<String> required) {
        return ChatCompletionTool.builder()
                .type(JsonValue.from("function"))
                .function(FunctionDefinition.builder()
                        .name(name)
                        .description(desc)
                        .parameters(JsonValue.from(Map.of("type", "object", "properties", props, "required", required)))
                        .build())
                .build();
    }

    private static String parseJsonArg(String json, String key) {
        String search = "\"" + key + "\":";
        int keyIdx = json.indexOf(search);
        if (keyIdx == -1) return "";
        int valStart = json.indexOf("\"", keyIdx + search.length()) + 1;
        int valEnd = -1;
        for (int i = valStart; i < json.length(); i++) {
            if (json.charAt(i) == '\"' && (i == 0 || json.charAt(i - 1) != '\\')) {
                int next = i + 1;
                while (next < json.length() && Character.isWhitespace(json.charAt(next))) next++;
                if (next >= json.length() || json.charAt(next) == ',' || json.charAt(next) == '}') {
                    valEnd = i;
                    break;
                }
            }
        }
        if (valEnd == -1) valEnd = json.length() - 1;
        return json.substring(valStart, valEnd).replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\");
    }
}