import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.chat.completions.ChatCompletionTool;
import com.openai.models.chat.completions.ChatCompletionCreateParams.Function;
import com.openai.core.JsonValue;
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
        String baseUrl = System.getenv("OPENROUTER_BASE_URL");
        if (baseUrl == null || baseUrl.isEmpty()) {
            baseUrl = "https://openrouter.ai/api/v1";
        }

        if (apiKey == null || apiKey.isEmpty()) {
            throw new RuntimeException("OPENROUTER_API_KEY is not set");
        }

        OpenAIClient client = OpenAIOkHttpClient.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .build();

        // 1. Build the parameters schema as a Map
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

        // 2. Define the Read tool
        // Since ChatCompletionTool.Type doesn't exist in this version, 
        // we pass the string "function" directly.
        ChatCompletionTool readTool = ChatCompletionTool.builder()
                .type("function") 
                .function(Function.builder()
                        .name("Read")
                        .description("Read and return the contents of a file")
                        .parameters(JsonValue.from(parametersMap))
                        .build())
                .build();

        // 3. Create request with advertised tool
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

        System.out.print(response.choices().get(0).message().content().orElse(""));
    }
}