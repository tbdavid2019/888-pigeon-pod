package top.asimov.pigeon.helper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.api.services.youtube.YouTube;
import com.google.api.services.youtube.model.Channel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.MessageSource;
import top.asimov.pigeon.config.OutboundProxyHolder;
import top.asimov.pigeon.config.ProxyExecutionScope;
import top.asimov.pigeon.config.YoutubeApiKeyHolder;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.helper.YoutubeApiExecutor.YoutubeExecutable;
import top.asimov.pigeon.model.enums.YoutubeApiMethod;

@ExtendWith(MockitoExtension.class)
class YoutubeHelperTest {

  @Mock
  private MessageSource messageSource;

  @Mock
  private YoutubeApiExecutor youtubeApiExecutor;

  @Mock
  private YoutubeServiceFactory youtubeServiceFactory;

  private YoutubeHelper youtubeHelper;
  private List<String> requestedUrls;

  @BeforeEach
  void setUp() throws Exception {
    YoutubeApiKeyHolder.updateYoutubeApiKey("test-api-key");
    requestedUrls = new ArrayList<>();

    OutboundProxyHolder proxyHolder = mock(OutboundProxyHolder.class);
    lenient().when(proxyHolder.current())
        .thenReturn(new OutboundProxyHolder.OutboundProxySettings(false, null, null, 0, null, null));

    ProxyExecutionScope proxyExecutionScope = new ProxyExecutionScope(proxyHolder);
    youtubeHelper = new YoutubeHelper(messageSource, youtubeApiExecutor, youtubeServiceFactory, proxyExecutionScope);

    lenient().when(messageSource.getMessage(any(String.class), any(), any(Locale.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    lenient().when(youtubeApiExecutor.execute(eq(YoutubeApiMethod.CHANNELS_LIST), any()))
        .thenAnswer(invocation -> {
          YoutubeExecutable<?> executable = invocation.getArgument(1);
          return executable.execute();
        });
  }

  @AfterEach
  void tearDown() {
    YoutubeApiKeyHolder.updateYoutubeApiKey(null);
  }

  private YouTube mockYouTubeClient(String jsonBody) {
    MockHttpTransport transport = new MockHttpTransport() {
      @Override
      public LowLevelHttpRequest buildRequest(String method, String url) {
        requestedUrls.add(url);
        return new MockLowLevelHttpRequest() {
          @Override
          public LowLevelHttpResponse execute() {
            MockLowLevelHttpResponse response = new MockLowLevelHttpResponse();
            response.setStatusCode(200);
            response.setContentType("application/json; charset=UTF-8");
            response.setContent(jsonBody);
            return response;
          }
        };
      }
    };
    return new YouTube.Builder(transport, JacksonFactory.getDefaultInstance(), null)
        .setApplicationName("test")
        .build();
  }

  @Test
  void fetchYoutubeChannel_handleUrlUsesForHandleInsteadOfSearch() throws Exception {
    when(youtubeServiceFactory.createCurrentClient()).thenReturn(mockYouTubeClient("""
        {
          "items": [
            {
              "id": "UCBmPfg0DAZkGy95qC6podRw",
              "snippet": { "title": "耗子在路上", "customUrl": "@mouseon" }
            }
          ]
        }
        """));

    Channel result = youtubeHelper.fetchYoutubeChannel("https://www.youtube.com/@mouseon");

    assertEquals("UCBmPfg0DAZkGy95qC6podRw", result.getId());
    assertEquals(1, requestedUrls.size());
    assertTrue(requestedUrls.get(0).contains("forHandle=@mouseon"),
        "Expected forHandle=@mouseon in URL: " + requestedUrls.get(0));
    verify(youtubeApiExecutor).execute(eq(YoutubeApiMethod.CHANNELS_LIST), any());
    verify(youtubeApiExecutor, never()).execute(eq(YoutubeApiMethod.SEARCH_LIST), any());
  }

  @Test
  void fetchYoutubeChannel_handleUrlStripsPathQueryAndFragment() throws Exception {
    when(youtubeServiceFactory.createCurrentClient()).thenReturn(mockYouTubeClient("""
        {
          "items": [
            { "id": "UCBmPfg0DAZkGy95qC6podRw" }
          ]
        }
        """));

    Channel result = youtubeHelper.fetchYoutubeChannel("https://www.youtube.com/@mouseon/videos?si=xyz#tab");

    assertEquals("UCBmPfg0DAZkGy95qC6podRw", result.getId());
    assertEquals(1, requestedUrls.size());
    assertTrue(requestedUrls.get(0).contains("forHandle=@mouseon"),
        "Expected clean handle in URL: " + requestedUrls.get(0));
  }

  @Test
  void fetchYoutubeChannel_channelUrlUsesIdParameter() throws Exception {
    when(youtubeServiceFactory.createCurrentClient()).thenReturn(mockYouTubeClient("""
        {
          "items": [
            { "id": "UCBmPfg0DAZkGy95qC6podRw" }
          ]
        }
        """));

    Channel result = youtubeHelper.fetchYoutubeChannel(
        "https://www.youtube.com/channel/UCBmPfg0DAZkGy95qC6podRw?sub_confirmation=1");

    assertEquals("UCBmPfg0DAZkGy95qC6podRw", result.getId());
    assertEquals(1, requestedUrls.size());
    assertTrue(requestedUrls.get(0).contains("id=UCBmPfg0DAZkGy95qC6podRw"),
        "Expected id parameter in URL: " + requestedUrls.get(0));
  }

  @Test
  void fetchYoutubeChannel_emptyHandleThrowsInvalidUrl() {
    assertThrows(BusinessException.class,
        () -> youtubeHelper.fetchYoutubeChannel("https://www.youtube.com/@"));
    verify(youtubeServiceFactory, never()).createCurrentClient();
  }
}
