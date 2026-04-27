import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionCreateParams;

// Updated imports to match the SDK structure
import com.openai.models.chat.completions.ChatCompletionTool; 
import com.openai.models.chat.completions.ChatCompletionCreateParams.Function;
import com.openai.models.JsonSchema; 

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
        
        // Define the Read tool
        ChatCompletionTool readTool = ChatCompletionTool.builder()
                .type(ChatCompletionTool.Type.FUNCTION)
                .function(Function.builder() // Use 'Function' instead of 'FunctionDefinition'
                        .name("Read")
                        .description("Read and return the contents of a file")
                        .parameters(JsonSchema.builder()
                                .putProperty("file_path", JsonSchema.builder()
                                        .type(JsonSchema.Type.STRING)
                                        .description("The path to the file to read")
                                        .build())
                                .addRequired("file_path")
                                .build())
                        .build())
                .build();

        // Build the request and ADD the tool
        ChatCompletion response = client.chat().completions().create(
                ChatCompletionCreateParams.builder()
                        .model("anthropic/claude-haiku-4.5")
                        .addUserMessage(prompt)
                        .addTool(readTool) // This is the crucial line!
                        .build()
        );

        if (response.choices().isEmpty()) {
            throw new RuntimeException("no choices in response");
        }

        System.out.print(response.choices().get(0).message().content().orElse(""));
    }
}