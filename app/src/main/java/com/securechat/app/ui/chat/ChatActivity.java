package com.securechat.app.ui.chat;

import android.animation.ObjectAnimator;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.securechat.app.R;
import com.securechat.app.crypto.KeyStoreManager;
import com.securechat.app.data.model.Message;
import com.securechat.app.ui.common.BaseActivity;
import com.securechat.app.ui.common.ViewModelFactory;
import com.securechat.app.utils.Constants;
import com.securechat.app.utils.DateUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Chat / Message Thread screen.
 * Per spec §3.5 Screen 5:
 * - Toolbar with contact info + E2E lock icon
 * - Message RecyclerView with sent/received bubbles
 * - Input bar with send/mic toggle
 * - Auto-scroll to bottom on new messages
 * - Date separators between messages from different days
 */
public class ChatActivity extends BaseActivity {

    private ChatViewModel viewModel;
    private MessageAdapter adapter;
    private RecyclerView recyclerView;
    private EditText messageInput;
    private ImageView sendButton;
    private ImageView micButton;
    private LinearLayoutManager layoutManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        // Get intent extras
        String conversationId = getIntent().getStringExtra(Constants.EXTRA_CONVERSATION_ID);
        String contactName = getIntent().getStringExtra(Constants.EXTRA_DISPLAY_NAME);
        String currentUserId = KeyStoreManager.getString(KeyStoreManager.KEY_USER_ID, "");

        // Initialize ViewModel
        viewModel = new ViewModelProvider(this, new ViewModelFactory(this))
                .get(ChatViewModel.class);
        viewModel.init(conversationId, currentUserId);

        setupToolbar(contactName);
        setupRecyclerView(currentUserId);
        setupInputBar();
        observeMessages();
    }

    private void setupToolbar(String contactName) {
        // Back button
        findViewById(R.id.backButton).setOnClickListener(v -> {
            finish();
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
        });

        // Contact name
        TextView nameView = findViewById(R.id.contactName);
        nameView.setText(contactName != null ? contactName : "Chat");

        // Avatar initial
        TextView avatarView = findViewById(R.id.contactAvatar);
        if (contactName != null && !contactName.isEmpty()) {
            avatarView.setText(String.valueOf(contactName.charAt(0)).toUpperCase());
        }

        // Status
        TextView statusView = findViewById(R.id.contactStatus);
        statusView.setText(getString(R.string.status_online));
    }

    private void setupRecyclerView(String currentUserId) {
        recyclerView = findViewById(R.id.messageRecyclerView);
        layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true); // Start from bottom
        recyclerView.setLayoutManager(layoutManager);

        adapter = new MessageAdapter(currentUserId);
        recyclerView.setAdapter(adapter);
    }

    private void setupInputBar() {
        messageInput = findViewById(R.id.messageInput);
        sendButton = findViewById(R.id.sendButton);
        micButton = findViewById(R.id.micButton);

        // Toggle send/mic button based on input
        messageInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                boolean hasText = s != null && s.toString().trim().length() > 0;
                sendButton.setVisibility(hasText ? View.VISIBLE : View.GONE);
                micButton.setVisibility(hasText ? View.GONE : View.VISIBLE);
            }
        });

        // Send button — with press animation
        sendButton.setOnClickListener(v -> {
            // Scale animation per spec §7.2: scale to 0.88 then bounce to 1.0
            ObjectAnimator scaleDown = ObjectAnimator.ofFloat(v, View.SCALE_X, 1f, 0.88f);
            scaleDown.setDuration(100);
            scaleDown.start();
            ObjectAnimator scaleDownY = ObjectAnimator.ofFloat(v, View.SCALE_Y, 1f, 0.88f);
            scaleDownY.setDuration(100);
            scaleDownY.start();

            v.postDelayed(() -> {
                ObjectAnimator scaleUp = ObjectAnimator.ofFloat(v, View.SCALE_X, 0.88f, 1f);
                scaleUp.setDuration(150);
                scaleUp.start();
                ObjectAnimator scaleUpY = ObjectAnimator.ofFloat(v, View.SCALE_Y, 0.88f, 1f);
                scaleUpY.setDuration(150);
                scaleUpY.start();
            }, 100);

            sendMessage();
        });
    }

    private void sendMessage() {
        String text = messageInput.getText() != null ? messageInput.getText().toString().trim() : "";
        if (text.isEmpty()) return;

        viewModel.sendMessage(text);
        messageInput.setText("");
    }

    @Override
    protected void onResume() {
        super.onResume();
        viewModel.markConversationAsRead();
    }

    private void observeMessages() {
        viewModel.getMessages().observe(this, messages -> {
            if (messages != null) {
                List<MessageAdapter.ChatItem> items = buildChatItems(messages);
                adapter.submitList(items);

                // Auto-scroll to bottom
                if (!items.isEmpty()) {
                    recyclerView.post(() ->
                            recyclerView.smoothScrollToPosition(items.size() - 1));
                }

                // Mark conversation as read since we are viewing it
                viewModel.markConversationAsRead();
            }
        });
    }

    /**
     * Builds the chat item list with date separators inserted between messages
     * from different days.
     */
    private List<MessageAdapter.ChatItem> buildChatItems(List<Message> messages) {
        List<MessageAdapter.ChatItem> items = new ArrayList<>();
        long lastTimestamp = 0;

        for (Message message : messages) {
            // Insert date separator if day changed
            if (lastTimestamp == 0 || DateUtils.isDifferentDay(lastTimestamp, message.getSentAt())) {
                String dateLabel = DateUtils.formatDateSeparator(message.getSentAt());
                items.add(MessageAdapter.ChatItem.dateSeparator(dateLabel));
            }

            items.add(MessageAdapter.ChatItem.message(message));
            lastTimestamp = message.getSentAt();
        }

        return items;
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
    }
}
